/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.task;

import jakarta.validation.constraints.NotBlank;

/**
 * 调度时间预览请求
 *
 * @param scheduleType 调度类型
 * @param scheduleConf 原生调度配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public record JobSchedulePreviewDTO(@NotBlank String scheduleType, String scheduleConf) {
}
