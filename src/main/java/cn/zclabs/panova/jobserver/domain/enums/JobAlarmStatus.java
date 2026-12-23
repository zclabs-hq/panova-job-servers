/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import lombok.Getter;

/**
 * 执行记录的失败告警状态，数值与 xxl_job_log.alarm_status 列保持一致
 * <p>
 * 失败巡检只处理待处理的记录，先把它改成处理中作为锁，完成重试和告警后再写入最终状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public enum JobAlarmStatus {

    /**
     * 处理中，失败巡检已锁定该记录，正在重试或告警
     */
    LOCKED(-1),
    /**
     * 待处理，新记录的默认值，失败后等待巡检
     */
    PENDING(0),
    /**
     * 无需告警，执行成功或任务已不存在
     */
    NOT_REQUIRED(1),
    /**
     * 告警成功
     */
    SUCCEEDED(2),
    /**
     * 告警失败，或重试已提交但后续处理出现异常
     */
    FAILED(3);

    /**
     * 写入 alarm_status 列的原生整数值
     */
    @Getter
    private final int nativeValue;

    /**
     * 登记告警状态对应的原生整数值
     *
     * @param nativeValue 原生告警状态整数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    JobAlarmStatus(int nativeValue) {
        this.nativeValue = nativeValue;
    }
}
