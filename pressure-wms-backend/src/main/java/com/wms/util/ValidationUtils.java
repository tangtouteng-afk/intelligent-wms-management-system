package com.wms.util;

import java.util.regex.Pattern;

/**
 * 校验工具类
 */
public class ValidationUtils {

    /** 手机号正则（中国大陆） */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    /** 邮箱正则 */
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    /** 纯数字正则 */
    private static final Pattern DIGIT_PATTERN = Pattern.compile("^\\d+$");

    /**
     * 校验手机号
     */
    public static boolean isValidPhone(String phone) {
        return phone != null && PHONE_PATTERN.matcher(phone).matches();
    }

    /**
     * 校验邮箱
     */
    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email).matches();
    }

    /**
     * 校验是否为空字符串
     */
    public static boolean isBlank(String str) {
        return str == null || str.trim().isEmpty();
    }

    /**
     * 校验是否非空
     */
    public static boolean isNotBlank(String str) {
        return !isBlank(str);
    }

    /**
     * 校验是否为纯数字
     */
    public static boolean isDigit(String str) {
        return str != null && DIGIT_PATTERN.matcher(str).matches();
    }

    /**
     * 校验长度是否在范围内
     */
    public static boolean isLengthValid(String str, int min, int max) {
        if (str == null) return min == 0;
        int len = str.length();
        return len >= min && len <= max;
    }

    /**
     * 校验对象是否为 null
     */
    public static boolean isNull(Object obj) {
        return obj == null;
    }

    /**
     * 校验对象是否非 null
     */
    public static boolean isNotNull(Object obj) {
        return obj != null;
    }
}