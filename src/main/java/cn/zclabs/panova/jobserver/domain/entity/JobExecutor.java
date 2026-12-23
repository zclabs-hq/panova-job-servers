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
import java.util.List;

/**
 * 执行器分组及注册地址
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Getter
@Setter
public class JobExecutor {

    /**
     * 记录主键
     */
    private int id;

    /**
     * 执行器标识
     */
    private String appName;

    /**
     * 执行器名称
     */
    private String name;

    /**
     * 注册地址类型
     */
    private int addressType;

    /**
     * 执行器地址列表
     */
    private String addressList;

    /**
     * 执行器通信令牌
     */
    private String accessToken;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 配置版本号
     */
    private Integer version;

    /**
     * 在线注册节点
     */
    private List<String> registryList;

}
