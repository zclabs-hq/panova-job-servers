/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.time;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/**
 * 只为 XXL-JOB Admin 日期边界使用上海时区，不修改主应用 JVM 默认时区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public final class JobDateUtils {

    /**
     * Admin 调度时区
     */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private JobDateUtils() {
    }

    /**
     * 返回独立的可变 TimeZone 对象
     *
     * @return {@link TimeZone} 上海时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static TimeZone timeZone() {
        return TimeZone.getTimeZone(ZONE);
    }

    /**
     * 获取当前时刻，沿用官方 Date 表示
     *
     * @return {@link Date} 当前时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date now() {
        return new Date();
    }

    /**
     * 格式化上海日期
     *
     * @param date 目标时刻
     * @return {@link String} yyyy-MM-dd
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String formatDate(Date date) {
        return formatter("yyyy-MM-dd").format(date);
    }

    /**
     * 格式化上海日期时间
     *
     * @param date 目标时刻
     * @return {@link String} yyyy-MM-dd HH:mm:ss
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String formatDateTime(Date date) {
        return formatter("yyyy-MM-dd HH:mm:ss").format(date);
    }

    /**
     * 解析上海日期的零点
     *
     * @param value yyyy-MM-dd 日期
     * @return {@link Date} 当日上海零点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date parseDate(String value) {
        return parse(value, "yyyy-MM-dd");
    }

    /**
     * 解析上海日期时间
     *
     * @param value yyyy-MM-dd HH:mm:ss 日期时间
     * @return {@link Date} 对应时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date parseDateTime(String value) {
        return parse(value, "yyyy-MM-dd HH:mm:ss");
    }

    /**
     * 取得目标时刻所在的上海日期零点
     *
     * @param date 目标时刻
     * @return {@link Date} 上海日期零点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date startOfDay(Date date) {
        Calendar calendar = Calendar.getInstance(timeZone());
        calendar.setTime(date);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }

    /**
     * 按上海日历增减天数
     *
     * @param date   原时刻
     * @param amount 天数变化
     * @return {@link Date} 调整后的时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date addDays(Date date, int amount) {
        return add(date, Calendar.DAY_OF_MONTH, amount);
    }

    /**
     * 按上海日历增减月数
     *
     * @param date   原时刻
     * @param amount 月数变化
     * @return {@link Date} 调整后的时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date addMonths(Date date, int amount) {
        return add(date, Calendar.MONTH, amount);
    }

    /**
     * 按上海日历增减年数
     *
     * @param date   原时刻
     * @param amount 年数变化
     * @return {@link Date} 调整后的时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static Date addYears(Date date, int amount) {
        return add(date, Calendar.YEAR, amount);
    }

    /**
     * 创建调用独享的上海时间格式器
     *
     * @param pattern 日期格式
     * @return {@link SimpleDateFormat} 格式器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static SimpleDateFormat formatter(String pattern) {
        SimpleDateFormat formatter = new SimpleDateFormat(pattern);
        formatter.setTimeZone(timeZone());
        formatter.setLenient(false);
        return formatter;
    }

    /**
     * 按指定格式解析上海本地时间
     *
     * @param value   日期文本
     * @param pattern 日期格式
     * @return {@link Date} 对应时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static Date parse(String value, String pattern) {
        try {
            SimpleDateFormat format = formatter(pattern);
            Date date = format.parse(value);
            if (!format.format(date).equals(value)) {
                throw new IllegalArgumentException("任务调度日期格式无效");
            }
            return date;
        } catch (ParseException ex) {
            throw new IllegalArgumentException("任务调度日期格式无效", ex);
        }
    }

    /**
     * 按上海日历调整指定字段
     *
     * @param date   原时刻
     * @param field  日历字段
     * @param amount 字段变化量
     * @return {@link Date} 调整后的时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static Date add(Date date, int field, int amount) {
        Calendar calendar = Calendar.getInstance(timeZone());
        calendar.setTime(date);
        calendar.add(field, amount);
        return calendar.getTime();
    }
}
