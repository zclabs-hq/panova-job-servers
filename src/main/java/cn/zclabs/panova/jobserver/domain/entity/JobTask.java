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
 * 任务配置与调度状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobTask {

    /**
     * 记录主键
     */
    private int id;

    /**
     * 执行器分组 ID
     */
    private int jobGroup;

    /**
     * 任务名称
     */
    private String name;

    /**
     * 创建时间
     */
    private Date addTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 负责人
     */
    private String author;

    /**
     * 告警邮箱
     */
    private String alarmEmail;

    /**
     * 调度类型
     */
    private String scheduleType;

    /**
     * 调度配置
     */
    private String scheduleConf;

    /**
     * 错过触发时的处理策略
     */
    private String misfireStrategy;

    /**
     * 执行器路由策略
     */
    private String executorRouteStrategy;

    /**
     * 处理器名称
     */
    private String executorHandler;

    /**
     * 执行参数
     */
    private String executorParam;

    /**
     * 阻塞处理策略
     */
    private String executorBlockStrategy;

    /**
     * 执行超时秒数
     */
    private int executorTimeout;

    /**
     * 失败重试次数
     */
    private int executorFailRetryCount;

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
     * 代码更新时间
     */
    private Date glueUpdatetime;

    /**
     * 子任务 ID 列表
     */
    private String childJobId;

    /**
     * 调度状态
     */
    private int triggerStatus;

    /**
     * 上次触发时间戳
     */
    private long triggerLastTime;

    /**
     * 下次触发时间戳
     */
    private long triggerNextTime;

    /**
     * 配置版本号
     */
    private Integer version;

    /**
     * 调度版本号
     */
    private long scheduleVersion;

}
