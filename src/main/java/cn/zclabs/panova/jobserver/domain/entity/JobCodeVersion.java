/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/**
 * 任务代码的历史版本
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobCodeVersion {

    /**
     * 记录主键
     */
    private int id;

    /**
     * 任务 ID
     */
    private int jobId;

    /**
     * 任务运行类型
     */
    private String glueType;

    /**
     * 代码正文
     */
    private String glueSource;

    /**
     * 代码备注
     */
    private String glueRemark;

    /**
     * 创建时间
     */
    private Date addTime;

    /**
     * 更新时间
     */
    private Date updateTime;

}
