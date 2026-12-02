package com.wms.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * 密码安全哈希工具类：
 * <ul>
 *   <li>新密码采用 NIST 推荐的 PBKDF2-HMAC-SHA256（128-bit 密码学随机盐 + 65,536 次密钥拉伸）；</li>
 *   <li>自描述存储格式：{@code {pbkdf2}$<iterations>$<base64Salt>$<base64Hash>}；</li>
 *   <li>比对全部采用 {@link MessageDigest#isEqual(byte[], byte[])} 常量时间比较防止时序侧信道攻击；</li>
 *   <li>向后兼容存量 32 位十六进制无盐 MD5 哈希，配合登录流程实现无感透明升级（Rehash-on-Login）。</li>
 * </ul>
 */
public final class PasswordUtils {

    public static final String PREFIX = "{pbkdf2}$";
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int DEFAULT_ITERATIONS = 65_536;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private PasswordUtils() {
    }

    /**
     * 对明文密码生成带随机盐的 PBKDF2-HMAC-SHA256 哈希串
     */
    public static String encode(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] hash = pbkdf2(rawPassword.toCharArray(), salt, DEFAULT_ITERATIONS, KEY_BITS);
        return PREFIX + DEFAULT_ITERATIONS
                + "$" + Base64.getEncoder().encodeToString(salt)
                + "$" + Base64.getEncoder().encodeToString(hash);
    }

    /**
     * 校验明文密码与数据库存储哈希是否匹配（兼容新 PBKDF2 格式与存量旧版 MD5）
     */
    public static boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isEmpty()) {
            return false;
        }
        if (storedHash.startsWith(PREFIX)) {
            return matchesPbkdf2(rawPassword, storedHash);
        }
        return matchesLegacyMd5(rawPassword, storedHash);
    }

    /**
     * 判断存储哈希是否为旧版无盐 MD5（登录验证通过后应自动重哈希升级）
     */
    public static boolean needsUpgrade(String storedHash) {
        return storedHash == null || !storedHash.startsWith(PREFIX);
    }

    private static boolean matchesPbkdf2(String rawPassword, String storedHash) {
        String[] parts = storedHash.split("\\$");
        if (parts.length != 4) {
            return false;
        }
        try {
            int iterations = Integer.parseInt(parts[1]);
            if (iterations < 1000 || iterations > 5_000_000) {
                return false;
            }
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            if (salt.length == 0 || expected.length == 0) {
                return false;
            }
            byte[] actual = pbkdf2(rawPassword.toCharArray(), salt, iterations, expected.length * 8);
            return MessageDigest.isEqual(actual, expected);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean matchesLegacyMd5(String rawPassword, String storedHash) {
        if (storedHash.length() != 32) {
            return false;
        }
        String computedHex = md5Hex(rawPassword);
        byte[] a = computedHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] b = storedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    static String md5Hex(String rawPassword) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte v : digest) {
                sb.append(String.format("%02x", v & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyBits) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyBits);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance(ALGORITHM);
            return skf.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }
}
