package com.wms.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 日期时间工具类
 */
public class DateUtils {

    /** 标准日期时间格式 */
    public static final String PATTERN_DATETIME = "yyyy-MM-dd HH:mm:ss";

    /** 标准日期格式 */
    public static final String PATTERN_DATE = "yyyy-MM-dd";

    /** 日期时间格式（无分隔符） */
    public static final String PATTERN_DATETIME_COMPACT = "yyyyMMddHHmmss";

    /** 日期格式（无分隔符） */
    public static final String PATTERN_DATE_COMPACT = "yyyyMMdd";

    /**
     * 格式化 LocalDateTime → 字符串
     */
    public static String format(LocalDateTime time) {
        return format(time, PATTERN_DATETIME);
    }

    /**
     * 格式化 LocalDateTime → 字符串（自定义格式）
     */
    public static String format(LocalDateTime time, String pattern) {
        if (time == null) return "";
        return time.format(DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * 格式化 LocalDate → 字符串
     */
    public static String format(LocalDate date) {
        return format(date, PATTERN_DATE);
    }

    /**
     * 格式化 LocalDate → 字符串（自定义格式）
     */
    public static String format(LocalDate date, String pattern) {
        if (date == null) return "";
        return date.format(DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * 解析字符串 → LocalDateTime
     */
    public static LocalDateTime parseDateTime(String timeStr) {
        return parseDateTime(timeStr, PATTERN_DATETIME);
    }

    /**
     * 解析字符串 → LocalDateTime（自定义格式）
     */
    public static LocalDateTime parseDateTime(String timeStr, String pattern) {
        if (timeStr == null || timeStr.isEmpty()) return null;
        return LocalDateTime.parse(timeStr, DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * 解析字符串 → LocalDate
     */
    public static LocalDate parseDate(String dateStr) {
        return parseDate(dateStr, PATTERN_DATE);
    }

    /**
     * 解析字符串 → LocalDate（自定义格式）
     */
    public static LocalDate parseDate(String dateStr, String pattern) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        return LocalDate.parse(dateStr, DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * 获取当前时间（LocalDateTime）
     */
    public static LocalDateTime now() {
        return LocalDateTime.now();
    }

    /**
     * 获取当前日期（LocalDate）
     */
    public static LocalDate today() {
        return LocalDate.now();
    }

    /**
     * 计算两个时间的间隔天数
     */
    public static long daysBetween(LocalDateTime start, LocalDateTime end) {
        return ChronoUnit.DAYS.between(start, end);
    }

    /**
     * 计算两个日期的间隔天数
     */
    public static long daysBetween(LocalDate start, LocalDate end) {
        return ChronoUnit.DAYS.between(start, end);
    }
}