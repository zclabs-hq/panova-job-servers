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
 * 一次任务触发与执行结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobExecution {

    /**
     * 记录主键
     */
    private long id;

    /**
     * 执行器分组 ID
     */
    private int jobGroup;

    /**
     * 任务 ID
     */
    private int jobId;

    /**
     * 执行器地址
     */
    private String executorAddress;

    /**
     * 处理器名称
     */
    private String executorHandler;

    /**
     * 执行参数
     */
    private String executorParam;

    /**
     * 分片参数
     */
    private String executorShardingParam;

    /**
     * 失败重试次数
     */
    private int executorFailRetryCount;

    /**
     * 触发时间
     */
    private Date triggerTime;

    /**
     * 触发结果码
     */
    private int triggerCode;

    /**
     * 触发结果说明
     */
    private String triggerMsg;

    /**
     * 执行结束时间
     */
    private Date handleTime;

    /**
     * 执行结果码
     */
    private int handleCode;

    /**
     * 执行结果说明
     */
    private String handleMsg;

    /**
     * 告警状态
     */
    private int alarmStatus;

}
