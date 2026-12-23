/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.strategy.MisfireDoNothing;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.strategy.MisfireFireOnceNow;
import lombok.Getter;

/**
 * 任务错过计划执行时间时的处理策略
 *
 * @author xuxueli 2020-10-29 21:11:23
 * @since 1.0.0 - 2026-07-11
 */
@Getter
public enum MisfireStrategyEnum {

    /**
     * 跳过已错过的计划执行
     */
    DO_NOTHING(JobMessageSource.getString("misfire_strategy_do_nothing"), new MisfireDoNothing()),

    /**
     * 立即补执行一次
     */
    FIRE_ONCE_NOW(JobMessageSource.getString("misfire_strategy_fire_once_now"), new MisfireFireOnceNow());

    /**
     * 策略显示名称
     */
    private final String title;
    /**
     * 错过计划时间后的处理逻辑
     */
    private final MisfireHandler misfireHandler;

    /**
     * 关联补偿策略的显示名称和处理实现
     *
     * @param title          显示名称
     * @param misfireHandler 错过计划时间后的处理实现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    MisfireStrategyEnum(String title, MisfireHandler misfireHandler) {
        this.title = title;
        this.misfireHandler = misfireHandler;
    }

    /**
     * 按枚举名称查找补偿策略，未匹配时使用指定的默认策略
     *
     * @param name        补偿策略的枚举名称
     * @param defaultItem 未匹配时使用的策略
     * @return {@link MisfireStrategyEnum} 匹配结果或默认策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public static MisfireStrategyEnum match(String name, MisfireStrategyEnum defaultItem) {
        for (MisfireStrategyEnum item : MisfireStrategyEnum.values()) {
            if (item.name().equals(name)) {
                return item;
            }
        }
        return defaultItem;
    }

}
