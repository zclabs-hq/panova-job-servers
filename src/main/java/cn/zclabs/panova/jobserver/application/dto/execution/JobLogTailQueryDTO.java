/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.execution;

import jakarta.validation.constraints.Min;

/**
 * 按行读取执行日志的请求
 *
 * @param fromLineNum 起始行号，省略时从第一行读取
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobLogTailQueryDTO(@Min(1) Integer fromLineNum) {
}
