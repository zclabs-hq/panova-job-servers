/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.execution;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 执行记录清理条件
 *
 * @param jobGroup 执行器分组 ID
 * @param jobId    任务 ID
 * @param type     原生清理策略，1–4 按时间、5–8 按条数、9 为全部
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobExecutionClearDTO(@NotNull @Min(0) Integer jobGroup, @NotNull @Min(0) Integer jobId,
                                   @NotNull @Min(1) Integer type) {
}
