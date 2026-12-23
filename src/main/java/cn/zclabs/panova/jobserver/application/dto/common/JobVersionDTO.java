/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.common;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 删除等仅需传入版本号的请求参数
 *
 * @param version 当前记录的版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
public record JobVersionDTO(@NotNull @Min(0) Integer version) {
}
