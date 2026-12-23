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
 * 任务配置的持久化记录
 *
 * @author xuxueli  2016-1-12 18:25:49
 * @since 1.0.0 - 2026-07-18
 */
@TableName(value = "xxl_job_info", schema = "public")
@Getter
@Setter
public class JobTaskDO {

    /**
     * 记录主键
     */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /**
     * 执行器分组主键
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
     * 任务负责人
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
     * 调度过期策略
     */
    private String misfireStrategy;

    /**
     * 执行器路由策略
     */
    private String executorRouteStrategy;
    /**
     * 执行器 Handler 名称
     */
    private String executorHandler;
    /**
     * 执行参数
     */
    private String executorParam;
    /**
     * 执行阻塞策略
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
     * GLUE 更新时间
     */
    private Date glueUpdatetime;

    /**
     * 逗号分隔的子任务 ID
     */
    private String childJobId;

    /**
     * 调度启停状态
     */
    private int triggerStatus;
    /**
     * 上次触发的 epoch 毫秒
     */
    private long triggerLastTime;
    /**
     * 下次触发的 epoch 毫秒
     */
    private long triggerNextTime;
    /**
     * 配置版本号，管理编辑、GLUE 保存、启停和执行器更新递增
     */
    private Integer version;
    /**
     * 调度版本号，启停或运行中修改调度配置时递增
     */
    private long scheduleVersion;

}
