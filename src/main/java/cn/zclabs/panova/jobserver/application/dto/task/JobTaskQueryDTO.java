/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.task;

import cn.zclabs.panova.jobserver.common.core.PageQuery;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 任务分页筛选条件，分页参数沿用项目 PageQuery
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobTaskQueryDTO extends PageQuery {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 执行器分组 ID
     */
    private Integer jobGroup;

    /**
     * 调度启停状态
     */
    private Integer triggerStatus;

    /**
     * 任务名称
     */
    private String name;

    /**
     * 处理器名称
     */
    private String executorHandler;

    /**
     * 负责人
     */
    private String author;
}
