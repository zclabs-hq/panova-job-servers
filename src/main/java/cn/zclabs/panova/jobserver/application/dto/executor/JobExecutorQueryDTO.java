/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.executor;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.zclabs.panova.jobserver.common.core.PageQuery;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 执行器分组分页筛选条件，分页参数沿用项目 PageQuery
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Getter
@Setter
public class JobExecutorQueryDTO extends PageQuery {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 执行器标识
     */
    @JsonProperty("appname")
    private String appName;

    /**
     * 执行器名称
     */
    private String name;
}
