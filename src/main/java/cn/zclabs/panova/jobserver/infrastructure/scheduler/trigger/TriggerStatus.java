/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger;

import lombok.Getter;

/**
 * 任务自动调度的启停状态
 *
 * @author xuxueli 2019-05-04
 * @since 1.0.0 - 2026-07-11
 */
@Getter
public enum TriggerStatus {

    /**
     * 未指定状态，只作 Mapper 参数标记，不写入数据库
     * <p>
     * 列表查询传入时不按状态筛选；调度线程回写下次触发时间时传入，数据库中的启停状态保持不变
     */
    UNSPECIFIED(-1, "unspecified"),

    /**
     * 停止自动调度
     */
    STOPPED(0, "stopped"),

    /**
     * 启用自动调度
     */
    RUNNING(1, "running");

    /**
     * 状态数值
     */
    private final int value;
    /**
     * 状态说明
     */
    private final String desc;

    /**
     * 关联调度启停状态的存储数值和说明
     *
     * @param value 状态值
     * @param desc  状态说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    TriggerStatus(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }

}
