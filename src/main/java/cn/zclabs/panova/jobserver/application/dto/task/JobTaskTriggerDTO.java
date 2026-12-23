/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.task;


/**
 * 手动触发的可选参数
 *
 * @param executorParam 执行参数
 * @param addressList   执行器地址列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public record JobTaskTriggerDTO(String executorParam, String addressList) {
}
