/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/**
 * 任务代码版本的持久化记录
 *
 * @author xuxueli 2016-5-19 17:57:46
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobCodeVersionDO {

    /**
     * 记录主键
     */
    private Integer id;
    /**
     * 任务主键
     */
    private int jobId;
    /**
     * 代码运行类型
     */
    private String glueType;
    /**
     * GLUE 源码
     */
    private String glueSource;
    /**
     * 代码版本备注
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
