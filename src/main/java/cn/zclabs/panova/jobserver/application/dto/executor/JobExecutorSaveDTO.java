/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.executor;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 执行器分组与注册地址
 *
 * @param id          执行器分组 ID
 * @param appName     执行器标识
 * @param name        执行器名称
 * @param addressType 地址类型，0 为自动注册、1 为手动录入
 * @param addressList 执行器地址列表
 * @param accessToken 执行器通信令牌，调度端与该分组执行器之间的请求均需携带；编辑时留空表示保留原令牌
 * @param version     当前版本号，编辑时必传，新增时可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
public record JobExecutorSaveDTO(Integer id, @JsonProperty("appname") @NotBlank String appName, @NotBlank String name,
                                 @NotNull Integer addressType, String addressList, String accessToken,
                                 @Min(0) Integer version) {
}
