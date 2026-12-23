/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/**
 * 任务执行记录的持久化对象
 *
 * @author xuxueli  2015-12-19 23:19:09
 * @since 1.0.0 - 2026-07-18
 */
@TableName(value = "xxl_job_log", schema = "public")
@Getter
@Setter
public class JobExecutionDO {

    /**
     * 记录主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 执行器分组主键
     */
    private int jobGroup;
    /**
     * 任务主键
     */
    private int jobId;

    /**
     * 实际执行器地址
     */
    private String executorAddress;
    /**
     * 执行器 Handler 名称
     */
    private String executorHandler;
    /**
     * 执行参数
     */
    private String executorParam;
    /**
     * 广播分片参数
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
     * 处理完成时间
     */
    private Date handleTime;
    /**
     * 处理结果码
     */
    private int handleCode;
    /**
     * 处理结果说明
     */
    private String handleMsg;

    /**
     * 失败告警状态
     */
    private int alarmStatus;

}
