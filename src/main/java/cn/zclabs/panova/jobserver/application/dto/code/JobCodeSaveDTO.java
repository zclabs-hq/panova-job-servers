/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.code;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 当前任务代码
 *
 * @param glueSource 代码正文
 * @param glueRemark 代码备注
 * @param version    读取代码时所属任务的配置版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobCodeSaveDTO(@NotBlank String glueSource, @NotBlank String glueRemark,
                             @NotNull @Min(0) Integer version) {
}
