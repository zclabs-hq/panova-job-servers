/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.type;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy.CronScheduleType;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy.FixRateScheduleType;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy.NoneScheduleType;
import lombok.Getter;

/**
 * 任务的自动调度方式及下一次执行时间的计算规则
 *
 * @author xuxueli 2020-10-29 21:11:23
 * @since 1.0.0 - 2026-07-11
 */
@Getter
public enum ScheduleTypeEnum {

    /**
     * 不安排后续触发
     */
    NONE(JobMessageSource.getString("schedule_type_none"), new NoneScheduleType()),

    /**
     * 按 Cron 表达式计算下一次执行时间
     */
    CRON(JobMessageSource.getString("schedule_type_cron"), new CronScheduleType()),

    /**
     * 按固定间隔调度，间隔单位为秒
     */
    FIX_RATE(JobMessageSource.getString("schedule_type_fix_rate"), new FixRateScheduleType());

    /**
     * 调度方式显示名称
     */
    private final String title;
    /**
     * 下一次执行时间的计算实现
     */
    private final ScheduleType scheduleType;

    /**
     * 关联调度方式的显示名称和执行时间计算实现
     *
     * @param title        显示名称
     * @param scheduleType 下一次执行时间的计算实现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    ScheduleTypeEnum(String title, ScheduleType scheduleType) {
        this.title = title;
        this.scheduleType = scheduleType;
    }

    /**
     * 按枚举名称查找调度方式，未匹配时使用指定的默认值
     *
     * @param name        调度方式的枚举名称
     * @param defaultItem 未匹配时使用的调度方式
     * @return {@link ScheduleTypeEnum} 匹配结果或默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public static ScheduleTypeEnum match(String name, ScheduleTypeEnum defaultItem) {
        for (ScheduleTypeEnum item : ScheduleTypeEnum.values()) {
            if (item.name().equals(name)) {
                return item;
            }
        }
        return defaultItem;
    }

}
