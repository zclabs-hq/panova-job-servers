/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import lombok.Getter;

import java.util.Arrays;

/**
 * 原生执行记录清理策略，数值与管理接口和 SQL 参数保持一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public enum JobLogClearStrategy {

    /**
     * 删除一个月以前的记录
     */
    OLDER_THAN_ONE_MONTH(1, AgeUnit.MONTHS, 1, 0),
    /**
     * 删除三个月以前的记录
     */
    OLDER_THAN_THREE_MONTHS(2, AgeUnit.MONTHS, 3, 0),
    /**
     * 删除六个月以前的记录
     */
    OLDER_THAN_SIX_MONTHS(3, AgeUnit.MONTHS, 6, 0),
    /**
     * 删除一年前的记录
     */
    OLDER_THAN_ONE_YEAR(4, AgeUnit.YEARS, 1, 0),
    /**
     * 保留最近一千条
     */
    KEEP_LATEST_1000(5, AgeUnit.NONE, 0, 1000),
    /**
     * 保留最近一万条
     */
    KEEP_LATEST_10000(6, AgeUnit.NONE, 0, 10000),
    /**
     * 保留最近三万条
     */
    KEEP_LATEST_30000(7, AgeUnit.NONE, 0, 30000),
    /**
     * 保留最近十万条
     */
    KEEP_LATEST_100000(8, AgeUnit.NONE, 0, 100000),
    /**
     * 清理全部匹配记录
     */
    ALL(9, AgeUnit.NONE, 0, 0);

    /**
     * 原管理接口使用的整数值
     */
    private final int nativeValue;
    /**
     * 按时间清理时采用的日历单位
     */
    @Getter
    private final AgeUnit ageUnit;
    /**
     * 向过去回溯的月数或年数
     */
    @Getter
    private final int ageAmount;
    /**
     * 按条数清理时保留的最近记录数
     */
    @Getter
    private final int keepCount;

    /**
     * 记录原生清理条件，不在领域枚举中计算时区日期
     *
     * @param nativeValue 原管理接口整数值
     * @param ageUnit     日历单位
     * @param ageAmount   回溯数量
     * @param keepCount   保留条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    JobLogClearStrategy(int nativeValue, AgeUnit ageUnit, int ageAmount, int keepCount) {
        this.nativeValue = nativeValue;
        this.ageUnit = ageUnit;
        this.ageAmount = ageAmount;
        this.keepCount = keepCount;
    }

    /**
     * 按原管理接口数值查找策略
     *
     * @param value 原生整数值
     * @return {@link JobLogClearStrategy} 匹配策略
     * @throws IllegalArgumentException 值不属于原生九种策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    public static JobLogClearStrategy fromNativeValue(int value) {
        return Arrays.stream(values()).filter(item -> item.nativeValue == value).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("日志清理类型无效"));
    }

    /**
     * 历史记录时间筛选单位，NONE 表示按保留条数或全部清理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    public enum AgeUnit {
        /**
         * 不使用时间边界
         */
        NONE,
        /**
         * 按上海日历月份回溯
         */
        MONTHS,
        /**
         * 按上海日历年份回溯
         */
        YEARS
    }
}
