package com.yuweix.kuafu.core.encrypt;


import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.jasypt.iv.IvGenerator;
import org.jasypt.iv.NoIvGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * @author yuwei
 */
public abstract class JasyptUtil {
    private static final Logger log = LoggerFactory.getLogger(JasyptUtil.class);


    /**
     * 默认前缀和后缀
     */
    private static final String DEFAULT_PREFIX = "ENC(";
    private static final String DEFAULT_SUFFIX = ")";


    /**
     * 解密
     */
    public static String decrypt(String password, String algorithm, String encryptedText) {
        return decrypt(password, algorithm, new NoIvGenerator(), encryptedText);
    }
    public static String decrypt(String password, String algorithm, String clzName, String encryptedText) {
        return decrypt(password, algorithm, clzName, null, null, encryptedText);
    }
    public static String decrypt(String password, String algorithm, IvGenerator ivGenerator, String encryptedText) {
        return decrypt(password, algorithm, ivGenerator, null, null, encryptedText);
    }
    public static String decrypt(String password, String algorithm, String clzName
            , String prefix, String suffix, String encryptedText) {
        return decrypt(password, algorithm, toInstance(clzName), prefix, suffix, encryptedText);
    }
    public static String decrypt(String password, String algorithm, IvGenerator ivGenerator
            , String prefix, String suffix, String encryptedText) {
        if (prefix == null) {
            prefix = DEFAULT_PREFIX;
        }
        prefix = prefix.trim();
        if (suffix == null) {
            suffix = DEFAULT_SUFFIX;
        }
        suffix = suffix.trim();
        if (encryptedText == null || "".equals(encryptedText)) {
            return encryptedText;
        }
        if (!encryptedText.startsWith(prefix) || !encryptedText.endsWith(suffix)) {
            return encryptedText;
        }
        StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
        encryptor.setPassword(password);
        encryptor.setAlgorithm(algorithm);
        encryptor.setIvGenerator(ivGenerator);

        // 去掉前缀和后缀
        String cleanText = encryptedText.replace(prefix, "").replace(suffix, "");
        return encryptor.decrypt(cleanText);
    }

    /**
     * 加密
     */
    public static String encrypt(String password, String algorithm, String plainText) {
        return encrypt(password, algorithm, new NoIvGenerator(), plainText);
    }
    public static String encrypt(String password, String algorithm, String clzName, String plainText) {
        return encrypt(password, algorithm, clzName, null, null, plainText);
    }
    public static String encrypt(String password, String algorithm, IvGenerator ivGenerator, String plainText) {
        return encrypt(password, algorithm, ivGenerator, null, null, plainText);
    }
    public static String encrypt(String password, String algorithm, String clzName
            , String prefix, String suffix, String plainText) {
        return encrypt(password, algorithm, toInstance(clzName), prefix, suffix, plainText);
    }
    public static String encrypt(String password, String algorithm, IvGenerator ivGenerator
            , String prefix, String suffix, String plainText) {
        if (ivGenerator == null) {
            ivGenerator = new NoIvGenerator();
        }
        if (prefix == null) {
            prefix = DEFAULT_PREFIX;
        }
        prefix = prefix.trim();
        if (suffix == null) {
            suffix = DEFAULT_SUFFIX;
        }
        suffix = suffix.trim();
        if (plainText == null || "".equals(plainText)) {
            return plainText;
        }
        if (plainText.startsWith(prefix) && plainText.endsWith(suffix)) {
            return plainText;
        }
        StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
        encryptor.setPassword(password);
        encryptor.setAlgorithm(algorithm);
        encryptor.setIvGenerator(ivGenerator);
        return prefix + encryptor.encrypt(plainText) + suffix;
    }

    @SuppressWarnings("unchecked")
    private static IvGenerator toInstance(String clzName) {
        if (clzName == null) {
            return null;
        }
        clzName = clzName.trim();
        if ("".equals(clzName)) {
            return null;
        }
        try {
            Class<?> clz = Class.forName(clzName);
            if (!IvGenerator.class.isAssignableFrom(clz)) {
                throw new RuntimeException("[" + clzName + "] is not the subclass of " + IvGenerator.class.getName() + ".");
            }
            return ((Class<? extends IvGenerator>) clz).getDeclaredConstructor().newInstance();
        } catch (Exception ex) {
            log.error("toInstance error, clzName: {}, Error: {}", clzName, ex.getMessage());
            throw new RuntimeException(ex);
        }
    }
}
