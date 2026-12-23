/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.assembler;

import cn.zclabs.panova.jobserver.common.mapstruct.JobMapStructConfiguration;
import cn.zclabs.panova.jobserver.domain.entity.JobCodeVersion;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.model.JobDailyReport;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 任务领域实体与调度表数据对象之间的字段映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Mapper(config = JobMapStructConfiguration.class)
public interface JobPersistenceAssembler {

    /**
     * 任务数据对象转领域实体
     *
     * @param value 数据库任务
     * @return {@link JobTask} 领域任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobTask toTask(JobTaskDO value);

    /**
     * 保存任务字段
     *
     * @param value 领域任务
     * @return {@link JobTaskDO} 数据库任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobTaskDO toTaskDO(JobTask value);

    /**
     * 执行器分组数据对象转领域实体
     *
     * @param value 数据库分组
     * @return {@link JobExecutor} 领域分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobExecutor toExecutor(JobExecutorDO value);

    /**
     * 保存执行器分组字段
     *
     * @param value 领域分组
     * @return {@link JobExecutorDO} 数据库分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobExecutorDO toExecutorDO(JobExecutor value);

    /**
     * 执行记录数据对象转领域实体
     *
     * @param value 数据库执行记录
     * @return {@link JobExecution} 领域执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobExecution toExecution(JobExecutionDO value);

    /**
     * 保存执行结果字段
     *
     * @param value 领域执行记录
     * @return {@link JobExecutionDO} 数据库执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobExecutionDO toExecutionDO(JobExecution value);

    /**
     * 代码历史数据对象转领域实体
     *
     * @param value 数据库历史版本
     * @return {@link JobCodeVersion} 领域历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobCodeVersion toCodeVersion(JobCodeVersionDO value);

    /**
     * 保存代码历史版本
     *
     * @param value 领域历史版本
     * @return {@link JobCodeVersionDO} 数据库历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobCodeVersionDO toCodeVersionDO(JobCodeVersion value);

    /**
     * 读取调度日报的日期及运行、成功、失败数量
     *
     * @param value 日报表对象
     * @return {@link JobDailyReport} 日报统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Mapping(target = "day", source = "triggerDay")
    @Mapping(target = "running", source = "runningCount")
    @Mapping(target = "success", source = "sucCount")
    @Mapping(target = "failure", source = "failCount")
    JobDailyReport toReport(JobDailyReportDO value);

    /**
     * 批量读取调度日报的日期及运行、成功、失败数量
     *
     * @param values 日报表对象列表
     * @return {@link List} 日报统计列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    List<JobDailyReport> toReports(List<JobDailyReportDO> values);
}
