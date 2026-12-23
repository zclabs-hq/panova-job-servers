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
 * Executor 注册节点的持久化记录
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Getter
@Setter
public class JobRegistryDO {

    /**
     * 记录主键
     */
    private Long id;
    /**
     * 注册类型
     */
    private String registryGroup;
    /**
     * 注册应用名称
     */
    private String registryKey;
    /**
     * 注册节点地址
     */
    private String registryValue;
    /**
     * 更新时间
     */
    private Date updateTime;

}
