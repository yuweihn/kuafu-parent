package com.yuweix.kuafu.web.filter;


import com.yuweix.kuafu.core.serialize.JsonUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.lang.reflect.Array;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;


/**
 * @author yuwei
 */
public class CacheContentHttpFilter extends AbstractFilter<CacheBodyRequestWrapper, ContentCachingResponseWrapper> {
	/**
	 * 日志中允许打印的最大响应体字符数，超出部分截断
	 */
	private static final int MAX_LOG_BODY_CHARS = 2000;

	/**
	 * 集合/Map/数组元素个数超过该值时不再打印内容，只打印类型与数量
	 */
	private static final int MAX_LOG_BODY_ELEMENTS = 100;

	/**
	 * 常见的二进制响应类型，这类响应只打印字节数，避免解码后产生乱码日志
	 */
	private static final String[] BINARY_CONTENT_TYPES = {
			"image/", "audio/", "video/",
			"application/octet-stream", "application/pdf", "application/zip", "application/gzip",
			"application/java-archive", "application/wasm", "application/x-7z-compressed",
			"application/x-rar-compressed", "application/x-tar", "application/x-bzip2",
			"application/vnd.ms-", "application/vnd.openxmlformats-officedocument."
	};

	@Override
	protected CacheBodyRequestWrapper wrap(HttpServletRequest request) {
		return new CacheBodyRequestWrapper(request);
	}

	@Override
	protected ContentCachingResponseWrapper wrap(HttpServletResponse response) {
		return new ContentCachingResponseWrapper(response);
	}

	@Override
	protected byte[] getRequestBodyBytes(CacheBodyRequestWrapper request) {
		return request.getRequestBody();
	}

	@Override
	protected Object getResponseBody(ContentCachingResponseWrapper response) {
		byte[] bytes = response.getContentAsByteArray();
		if (bytes == null || bytes.length <= 0) {
			return "";
		}
		try {
			if (isBinaryResponse(response, bytes)) {
				return "<binary length=" + bytes.length + ">";
			}

			String text = new String(bytes, resolveCharset(response));
			if (text.isEmpty()) {
				return "";
			}

			Integer maxSize = getMaxResponseSize();
			if (maxSize != null && maxSize < 0) {
				// 保持父类语义：显式配置为负数表示不限制
				return limit(text, null);
			}
			if (maxSize != null) {
				if (maxSize == 0) {
					return null;
				}
				if (text.length() > maxSize) {
					text = text.substring(0, maxSize) + "......";
				}
				return limit(text, null);
			}

			// 未配置maxResponseSize时，按AbstractHttpRequest#buildLogBody的策略做保护
			Object parsed = null;
			String trimmed = text.trim();
			if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
				parsed = JsonUtil.toObjectIgnoreE(text);
			}
			int size = elementSize(parsed);
			if (size > MAX_LOG_BODY_ELEMENTS) {
				return "<" + parsed.getClass().getSimpleName() + " size=" + size + ">";
			}
			if (text.length() > MAX_LOG_BODY_CHARS) {
				return text.substring(0, MAX_LOG_BODY_CHARS)
						+ "...<truncated, totalLength=" + text.length() + ">";
			}
			return parsed != null ? parsed : text;
		} catch (Throwable ex) {
			// 日志处理失败不能影响响应写出
			return "<read response body failed: " + ex.getClass().getSimpleName() + ">";
		}
	}

	/**
	 * 根据响应类型或字节内容判断是否为二进制响应
	 */
	private static boolean isBinaryResponse(ContentCachingResponseWrapper response, byte[] bytes) {
		String contentType = response.getContentType();
		if (contentType == null || contentType.isEmpty()) {
			contentType = response.getHeader("Content-Type");
		}
		if (contentType != null && !contentType.isEmpty()) {
			String lower = contentType.toLowerCase(Locale.ENGLISH);
			for (String type : BINARY_CONTENT_TYPES) {
				if (lower.contains(type)) {
					return true;
				}
			}
		}
		int end = Math.min(bytes.length, 1024);
		for (int i = 0; i < end; i++) {
			if (bytes[i] == 0) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 优先使用响应声明的字符集，非法或未声明时回退到过滤器配置的字符集，再回退到UTF-8
	 */
	private Charset resolveCharset(ContentCachingResponseWrapper response) {
		String[] candidates = {response.getCharacterEncoding(), getEncoding()};
		for (String candidate : candidates) {
			if (candidate == null || candidate.trim().isEmpty()) {
				continue;
			}
			try {
				return Charset.forName(candidate);
			} catch (Exception ignored) {
			}
		}
		return StandardCharsets.UTF_8;
	}

	/**
	 * 获取集合/Map/数组的元素个数，非容器类型返回-1
	 */
	private static int elementSize(Object body) {
		if (body == null) {
			return -1;
		}
		if (body instanceof Collection) {
			return ((Collection<?>) body).size();
		}
		if (body instanceof Map) {
			return ((Map<?, ?>) body).size();
		}
		if (body.getClass().isArray()) {
			return Array.getLength(body);
		}
		return -1;
	}

	protected void writeResponseBody(ContentCachingResponseWrapper response) {
		try {
			response.copyBodyToResponse();
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	protected void afterFilter(CacheBodyRequestWrapper request, ContentCachingResponseWrapper response) {
		super.afterFilter(request, response);
		this.writeResponseBody(response);
	}
}
