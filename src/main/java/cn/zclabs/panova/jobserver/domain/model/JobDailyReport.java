/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.model;

import java.util.Date;

/**
 * 原生执行日报统计，不引入租户业务字段
 *
 * @param day     统计日
 * @param running 运行中次数
 * @param success 成功次数
 * @param failure 失败次数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public record JobDailyReport(Date day, int running, int success, int failure) {
}
