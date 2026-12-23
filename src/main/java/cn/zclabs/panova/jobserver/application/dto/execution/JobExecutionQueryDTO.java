/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.execution;

import cn.zclabs.panova.jobserver.common.core.PageQuery;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 执行记录分页筛选条件，分页参数沿用项目 PageQuery
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobExecutionQueryDTO extends PageQuery {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 历史执行器分组 ID
     */
    private Integer jobGroup;

    /**
     * 任务 ID
     */
    private Integer jobId;

    /**
     * 执行记录状态
     */
    private Integer logStatus;

    /**
     * 上海时间范围
     */
    private String filterTime;
}
