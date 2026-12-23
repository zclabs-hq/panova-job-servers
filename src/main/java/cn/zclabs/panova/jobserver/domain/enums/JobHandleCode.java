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
 * 调度和执行结果码，与 XXL-JOB 的 XxlJobContext.HANDLE_CODE_* 一致，由测试保证两边取值相同
 * <p>
 * 前端按它判断执行记录是否还在运行、能否终止
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
public enum JobHandleCode {

    /**
     * 尚未回报结果，与 {@link JobExecutionStatus#UNREPORTED_CODE} 相同
     */
    PENDING(JobExecutionStatus.UNREPORTED_CODE),

    /**
     * 成功
     */
    SUCCESS(200),

    /**
     * 失败
     */
    FAIL(500),

    /**
     * 执行超时
     */
    TIMEOUT(502);

    /**
     * 写入执行记录的结果码
     */
    private final int code;

    /**
     * 登记结果码
     *
     * @param code 写入执行记录的结果码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobHandleCode(int code) {
        this.code = code;
    }
}
