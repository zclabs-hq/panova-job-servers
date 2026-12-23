/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.execution;

import lombok.Builder;


/**
 * 执行日志按行读取结果
 *
 * @param fromLineNum 起始行号
 * @param toLineNum   结束行号
 * @param logContent  执行日志正文
 * @param end         日志是否结束
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobLogTailVO(Integer fromLineNum, Integer toLineNum, String logContent, Boolean end) {
}
