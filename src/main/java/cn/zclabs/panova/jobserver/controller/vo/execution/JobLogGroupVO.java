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
 * 执行记录查询可选分组，保留已删除分组的历史归属
 *
 * @param id   执行器分组 ID
 * @param name 当前分组名称或已删除分组的显示名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobLogGroupVO(int id, String name) {
}
