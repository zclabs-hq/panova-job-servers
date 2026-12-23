/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.execution;

import lombok.Builder;

import java.util.List;

/**
 * 当前操作者的执行记录查询范围
 *
 * @param allGroups 是否允许不指定分组查询全部可见记录
 * @param groups    当前和历史记录中的授权分组
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobLogScopeVO(boolean allGroups, List<JobLogGroupVO> groups) {
}
