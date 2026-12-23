/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import lombok.Getter;

/**
 * 任务本次执行的触发来源
 *
 * @author xuxueli 2018-09-16 04:56:41
 * @since 1.0.0 - 2026-07-11
 */
@Getter
public enum TriggerTypeEnum {

    /**
     * 管理端手动触发
     */
    MANUAL(JobMessageSource.getString("jobconf_trigger_type_manual")),
    /**
     * 计划时间触发
     */
    CRON(JobMessageSource.getString("jobconf_trigger_type_cron")),
    /**
     * 失败后的重试触发
     */
    RETRY(JobMessageSource.getString("jobconf_trigger_type_retry")),
    /**
     * 父任务成功后触发子任务
     */
    PARENT(JobMessageSource.getString("jobconf_trigger_type_parent")),
    /**
     * 协议调用触发
     */
    API(JobMessageSource.getString("jobconf_trigger_type_api")),
    /**
     * 错过计划时间后的补发
     */
    MISFIRE(JobMessageSource.getString("jobconf_trigger_type_misfire"));

    /**
     * 设置触发来源的显示名称
     *
     * @param title 显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    TriggerTypeEnum(String title) {
        this.title = title;
    }

    /**
     * 触发来源显示名称
     */
    private final String title;

}
