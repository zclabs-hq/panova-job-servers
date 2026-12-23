/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.overview;

import jakarta.validation.constraints.NotBlank;

/**
 * 调度趋势的时间范围
 *
 * @param startDate 上海起始时间
 * @param endDate   上海结束时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobChartQueryDTO(@NotBlank String startDate, @NotBlank String endDate) {
}
