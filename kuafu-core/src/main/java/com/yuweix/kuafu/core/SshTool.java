package com.yuweix.kuafu.core;


import com.jcraft.jsch.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.*;


/**
 * 目标服务器 SSH/SFTP 工具类(jsch)
 * @author yuwei
 */
public class SshTool {
	private static final Logger log = LoggerFactory.getLogger(SshTool.class);

	/** 阻塞读输出的执行器: 读操作放到守护线程, 主线程按超时返回, 避免 JSch 阻塞读无法唤醒 */
	private static final ExecutorService READ_EXECUTOR = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "ssh-reader");
		t.setDaemon(true);
		return t;
	});

	private SshTool() {}


	/**
	 * SSH 连接与命令执行配置
	 */
	public static final class SshOptions {
		private final long connectTimeout;
		private final long execTimeout;
		private final boolean strictHostKey;
		private final boolean useSudo;

		/**
		 * @param connectTimeout 连接超时(毫秒)
		 * @param execTimeout    命令执行超时(毫秒)
		 * @param strictHostKey  是否严格校验目标机 host key
		 * @param useSudo        远程命令是否使用 sudo
		 */
		public SshOptions(long connectTimeout, long execTimeout, boolean strictHostKey, boolean useSudo) {
			this.connectTimeout = connectTimeout > 0L ? Math.min(connectTimeout, Integer.MAX_VALUE) : 10000L;
			this.execTimeout = execTimeout > 0L ? execTimeout : 60000L;
			this.strictHostKey = strictHostKey;
			this.useSudo = useSudo;
		}

		public long connectTimeout() {
			return connectTimeout;
		}

		public long execTimeout() {
			return execTimeout;
		}

		public boolean strictHostKey() {
			return strictHostKey;
		}

		public boolean useSudo() {
			return useSudo;
		}

		public static SshOptions defaults() {
			return new SshOptions(10000L, 60000L, false, false);
		}
	}


	/**
	 * 建立 SSH 连接
	 *
	 * @param host       目标机 IP/域名
	 * @param port       SSH 端口, 小于等于 0 时取 22
	 * @param user       SSH 用户
	 * @param password   密码(authType=1)
	 * @param privateKey 私钥内容(authType=2)
	 * @param passphrase 私钥口令, 可为空
	 */
	public static Session connect(String host, int port, String user, String password, String privateKey, String passphrase, SshOptions options) {
		long start = System.currentTimeMillis();
		int realPort = port <= 0 ? 22 : port;
		boolean connected = false;
		try {
			JSch jsch = new JSch();
			Session session = jsch.getSession(user, host, realPort);

			if (privateKey != null && !"".equals(privateKey.trim())) {
				byte[] keyBytes = privateKey.getBytes(StandardCharsets.UTF_8);
				byte[] passBytes = passphrase == null || "".equals(passphrase.trim())
						? null
						: passphrase.getBytes(StandardCharsets.UTF_8);
				jsch.addIdentity("ngxx-" + host, keyBytes, null, passBytes);
			}
			if (password != null && !"".equals(password)) {
				session.setPassword(password);
			}

			session.setConfig("StrictHostKeyChecking", options.strictHostKey() ? "yes" : "no");
			session.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password");
			session.setServerAliveInterval(15 * 1000);
			session.connect((int) options.connectTimeout());
			connected = true;
			return session;
		} catch (JSchException ex) {
			log.error("连接目标服务器失败, host: {}, port: {}, Error: {}", host, realPort, ex.getMessage(), ex);
			throw new RuntimeException("SSH连接失败: " + ex.getMessage(), ex);
		} finally {
			long cost = System.currentTimeMillis() - start;
			if (connected) {
				log.info("SSH连接成功, host: {}, port: {}, 耗时: {}ms", host, realPort, cost);
			} else {
				log.error("SSH连接失败, host: {}, port: {}, 耗时: {}ms", host, realPort, cost);
			}
		}
	}

	/**
	 * 执行远程命令
	 */
	public static SshResult exec(Session session, String command, SshOptions options) {
		ChannelExec channel = null;
		try {
			channel = (ChannelExec) session.openChannel("exec");
			channel.setCommand(command);
			channel.setInputStream(null);
			channel.connect((int) options.connectTimeout());

			SshResult result = new SshResult();
			//stdout 与 stderr 必须并发读取: 顺序读会导致第二条流收不到 EOF 而一直阻塞
			final ChannelExec execChannel = channel;
			final InputStream stdout = execChannel.getInputStream();
			final InputStream stderr = execChannel.getErrStream();
			ByteArrayOutputStream outBos = new ByteArrayOutputStream();
			ByteArrayOutputStream errBos = new ByteArrayOutputStream();
			Future<?> outReader = READ_EXECUTOR.submit(() -> drain(stdout, outBos));
			Future<?> errReader = READ_EXECUTOR.submit(() -> drain(stderr, errBos));
			awaitRead(outReader, outBos, execChannel, options.execTimeout());
			awaitRead(errReader, errBos, execChannel, options.execTimeout());
			result.setStdout(outBos.toString(StandardCharsets.UTF_8));
			result.setStderr(errBos.toString(StandardCharsets.UTF_8));
			result.setExitStatus(execChannel.getExitStatus());
			log.info("exec执行远程命令[{}] exit={} stdout={} stderr={}", command, result.getExitStatus(), result.getStdout(), result.getStderr());
			return result;
		} catch (Exception ex) {
			log.error("exec执行远程命令失败, command: {}, Error: {}", command, ex.getMessage(), ex);
			return SshResult.ofError(ex);
		} finally {
			disconnect(channel);
		}
	}

	/**
	 * options.useSudo() 为 true 时包装 sudo -S, 密码从标准输入传入
	 */
	public static SshResult sudoExec(Session session, String password, String command, SshOptions options) {
		if (!options.useSudo()) {
			return exec(session, command, options);
		}
		long start = System.currentTimeMillis();
		String sudo = "sudo -S -p '' " + command;
		ChannelExec channel = null;
		boolean executed = false;
		try {
			channel = (ChannelExec) session.openChannel("exec");
			channel.setCommand(sudo);
			channel.connect((int) options.connectTimeout());

			SshResult result = new SshResult();
			//先把密码写入 stdin 并关闭, 再读输出, 避免 sudo 继续等待输入造成互相阻塞
			if (password != null && !"".equals(password)) {
				try (OutputStream os = channel.getOutputStream()) {
					os.write((password + "\n").getBytes(StandardCharsets.UTF_8));
					os.flush();
				}
			}
			final ChannelExec execChannel = channel;
			final InputStream stdout = execChannel.getInputStream();
			final InputStream stderr = execChannel.getErrStream();
			ByteArrayOutputStream outBos = new ByteArrayOutputStream();
			ByteArrayOutputStream errBos = new ByteArrayOutputStream();
			Future<?> outReader = READ_EXECUTOR.submit(() -> drain(stdout, outBos));
			Future<?> errReader = READ_EXECUTOR.submit(() -> drain(stderr, errBos));
			awaitRead(outReader, outBos, execChannel, options.execTimeout());
			awaitRead(errReader, errBos, execChannel, options.execTimeout());
			result.setStdout(outBos.toString(StandardCharsets.UTF_8));
			result.setStderr(errBos.toString(StandardCharsets.UTF_8));
			result.setExitStatus(execChannel.getExitStatus());
			log.info("sudoExec执行远程命令[{}] exit={} stdout={} stderr={}", sudo, result.getExitStatus(), result.getStdout(), result.getStderr());
			executed = true;
			return result;
		} catch (Exception ex) {
			log.error("sudoExec执行远程命令失败, sudo: {}, Error: {}", sudo, ex.getMessage(), ex);
			return SshResult.ofError(ex);
		} finally {
			long cost = System.currentTimeMillis() - start;
			if (executed) {
				log.info("sudo执行完成, command: {}, 耗时: {}ms", command, cost);
			} else {
				log.error("sudo执行失败, command: {}, 耗时: {}ms", command, cost);
			}
			disconnect(channel);
		}
	}

	/**
	 * 创建远程目录(已存在则忽略)
	 */
	public static SshResult mkdirs(Session session, String remoteDir, SshOptions options) {
		return exec(session, "mkdir -p " + quote(remoteDir), options);
	}

	/**
	 * 上传文件, key 为远程绝对路径, value 为文件内容
	 */
	public static SshResult upload(Session session, Map<String, byte[]> files, SshOptions options) {
		long start = System.currentTimeMillis();
		int fileCount = files == null ? 0 : files.size();
		ChannelSftp channel = null;
		boolean uploaded = false;
		try {
			channel = (ChannelSftp) session.openChannel("sftp");
			channel.connect((int) options.connectTimeout());

			for (Map.Entry<String, byte[]> entry: files.entrySet()) {
				byte[] data = entry.getValue() == null ? new byte[0] : entry.getValue();
				try (ByteArrayInputStream bis = new ByteArrayInputStream(data)) {
					channel.put(bis, entry.getKey(), ChannelSftp.OVERWRITE);
				}
			}

			SshResult result = new SshResult();
			result.setExitStatus(0);
			uploaded = true;
			return result;
		} catch (Exception ex) {
			log.error("上传文件到目标机失败, Error: {}", ex.getMessage(), ex);
			return SshResult.ofError(ex);
		} finally {
			long cost = System.currentTimeMillis() - start;
			if (uploaded) {
				log.info("SFTP上传完成, fileCount: {}, cost: {}ms", fileCount, cost);
			} else {
				log.error("SFTP上传失败, fileCount: {}, cost: {}ms", fileCount, cost);
			}
			disconnect(channel);
		}
	}

	/**
	 * 读取远程文件内容, 文件不存在时返回 null
	 */
	public static String cat(Session session, String remotePath, SshOptions options) {
		SshResult result = exec(session, "cat " + quote(remotePath) + " 2>/dev/null", options);
		return result.isSuccess() ? result.getStdout() : null;
	}

	/**
	 * shell 单引号转义, 避免路径/参数注入
	 */
	public static String quote(String value) {
		if (value == null) {
			return "''";
		}
		return "'" + value.replace("'", "'\"'\"'") + "'";
	}

	public static void close(Session session) {
		if (session != null && session.isConnected()) {
			session.disconnect();
		}
	}

	private static void disconnect(Channel channel) {
		if (channel != null && channel.isConnected()) {
			channel.disconnect();
		}
	}

	/**
	 * 阻塞读取流内容, 直到返回 -1(EOF) 为止
	 */
	private static void drain(InputStream in, ByteArrayOutputStream bos) {
		if (in == null) {
			return;
		}
		try {
			byte[] buffer = new byte[1024];
			int len;
			while ((len = in.read(buffer)) != -1) {
				if (len > 0) {
					bos.write(buffer, 0, len);
				}
			}
		} catch (Exception ex) {
			log.error("读取远程命令输出失败, Error: {}", ex.getMessage(), ex);
		}
	}

	/**
	 * 等待读取线程结束, 超时则强制关闭通道让读取退出
	 */
	private static void awaitRead(Future<?> reader, ByteArrayOutputStream bos, Channel channel, long timeout) {
		try {
			reader.get(timeout, TimeUnit.MILLISECONDS);
			log.info("读取远程命令输出完成, length: {}", bos.size());
		} catch (TimeoutException ex) {
			log.error("读取远程命令输出超时, 强制关闭通道, 已读取{}字节", bos.size());
			reader.cancel(true);
			if (channel != null) {
				channel.disconnect();
			}
		} catch (Exception ex) {
			log.error("读取远程命令输出失败, Error: {}", ex.getMessage(), ex);
			reader.cancel(true);
			if (channel != null) {
				channel.disconnect();
			}
		}
	}


	/**
	 * 远程命令执行结果
	 */
	public static class SshResult {
		/**
		 * 退出码, -1 表示未拿到结果, -2 表示执行异常
		 */
		private int exitStatus = -1;
		private String stdout = "";
		private String stderr = "";
		private String error;

		public int getExitStatus() {
			return exitStatus;
		}

		public void setExitStatus(int exitStatus) {
			this.exitStatus = exitStatus;
		}

		public String getStdout() {
			return stdout;
		}

		public void setStdout(String stdout) {
			this.stdout = stdout;
		}

		public String getStderr() {
			return stderr;
		}

		public void setStderr(String stderr) {
			this.stderr = stderr;
		}

		public String getError() {
			return error;
		}

		public void setError(String error) {
			this.error = error;
		}

		public boolean isSuccess() {
			return exitStatus == 0;
		}

		/**
		 * 命令输出(stdout + stderr)
		 */
		public String getOutput() {
			StringBuilder builder = new StringBuilder("");
			if (stdout != null && !"".equals(stdout.trim())) {
				builder.append(stdout.trim());
			}
			if (stderr != null && !"".equals(stderr.trim())) {
				builder.append(builder.length() <= 0 ? "" : "\n").append(stderr.trim());
			}
			if (error != null && !"".equals(error)) {
				builder.append(builder.length() <= 0 ? "" : "\n").append(error);
			}
			return builder.toString();
		}

		static SshResult ofError(Exception e) {
			SshResult result = new SshResult();
			result.setExitStatus(-2);
			result.setError(e.getClass().getSimpleName() + ": " + e.getMessage());
			return result;
		}
	}

	/**
	 * 从 `nginx version: nginx/1.24.0` 中提取版本号
	 */
	public static String parseVersion(String output) {
		if (output == null) {
			return "";
		}
		for (String line: output.split("\n")) {
			int idx = line.indexOf("nginx/");
			if (idx >= 0) {
				return line.substring(idx).trim();
			}
		}
		return output.trim();
	}
}
