/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.overview;

import lombok.Builder;


/**
 * 任务调度概览统计
 *
 * @param jobInfoCount       任务数量
 * @param jobLogCount        执行记录数量
 * @param jobLogSuccessCount 成功记录数量
 * @param executorCount      执行器数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobOverviewVO(Integer jobInfoCount, Integer jobLogCount, Integer jobLogSuccessCount,
                            Integer executorCount) {
}
