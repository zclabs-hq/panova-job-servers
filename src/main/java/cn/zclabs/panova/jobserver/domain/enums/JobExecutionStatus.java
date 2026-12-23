/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import com.xxl.job.core.context.XxlJobContext;
import lombok.Getter;

import java.util.Arrays;

/**
 * 执行记录筛选状态，沿用 XXL-JOB 的筛选值与结果码组合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public enum JobExecutionStatus {

    /**
     * 执行结果成功
     */
    SUCCESS(1),
    /**
     * 触发或执行返回失败结果
     */
    FAILURE(2),
    /**
     * 触发成功且尚未回报执行结果
     */
    RUNNING(3);

    /**
     * 触发或执行结果尚未回报时的结果码
     */
    public static final int UNREPORTED_CODE = 0;

    /**
     * XXL-JOB 管理接口的筛选值
     */
    @Getter
    private final int nativeValue;

    /**
     * 登记执行记录筛选值
     *
     * @param nativeValue XXL-JOB 管理接口的筛选值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecutionStatus(int nativeValue) {
        this.nativeValue = nativeValue;
    }

    /**
     * 解释页面筛选值，空值或未知值沿用不筛选状态的行为
     *
     * @param nativeValue 页面筛选值
     * @return {@link JobExecutionStatus} 对应筛选状态；不筛选时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static JobExecutionStatus fromNativeValue(Integer nativeValue) {
        if (nativeValue == null) {
            return null;
        }

        return Arrays.stream(values()).filter(status -> status.nativeValue == nativeValue).findFirst().orElse(null);
    }

    /**
     * 按触发结果和执行结果判断是否满足当前筛选状态
     *
     * @param triggerCode 触发结果码
     * @param handleCode  执行结果码
     * @return {@code boolean} 是否匹配当前状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public boolean matches(int triggerCode, int handleCode) {
        return switch (this) {
            case SUCCESS -> handleCode == XxlJobContext.HANDLE_CODE_SUCCESS;
            case FAILURE -> (triggerCode != UNREPORTED_CODE && triggerCode != XxlJobContext.HANDLE_CODE_SUCCESS)
                || (handleCode != UNREPORTED_CODE && handleCode != XxlJobContext.HANDLE_CODE_SUCCESS);
            case RUNNING -> triggerCode == XxlJobContext.HANDLE_CODE_SUCCESS && handleCode == UNREPORTED_CODE;
        };
    }
}
