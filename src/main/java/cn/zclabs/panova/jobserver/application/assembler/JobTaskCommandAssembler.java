/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.assembler;

import cn.zclabs.panova.jobserver.common.mapstruct.JobMapStructConfiguration;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskSaveDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskTriggerDTO;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import com.xxl.job.core.openapi.admin.dto.JobAddRequest;
import com.xxl.job.core.openapi.admin.dto.JobTriggerRequest;
import com.xxl.job.core.openapi.admin.dto.JobUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

/**
 * 将已校验的任务输入转换为领域写模型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Mapper(config = JobMapStructConfiguration.class)
public interface JobTaskCommandAssembler {

    /**
     * 新任务不接受请求体指定的 ID 和运行时状态
     *
     * @param input 新增参数
     * @return {@link JobTask} 待保存任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "jobGroup", source = "jobGroup")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "author", source = "author")
    @Mapping(target = "alarmEmail", source = "alarmEmail")
    @Mapping(target = "scheduleType", source = "scheduleType")
    @Mapping(target = "scheduleConf", source = "scheduleConf")
    @Mapping(target = "misfireStrategy", source = "misfireStrategy")
    @Mapping(target = "executorRouteStrategy", source = "executorRouteStrategy")
    @Mapping(target = "executorHandler", source = "executorHandler")
    @Mapping(target = "executorParam", source = "executorParam")
    @Mapping(target = "executorBlockStrategy", source = "executorBlockStrategy")
    @Mapping(target = "executorTimeout", source = "executorTimeout")
    @Mapping(target = "executorFailRetryCount", source = "executorFailRetryCount")
    @Mapping(target = "glueType", source = "glueType")
    @Mapping(target = "glueSource", source = "glueSource")
    @Mapping(target = "glueRemark", source = "glueRemark")
    @Mapping(target = "childJobId", source = "childJobId")
    JobTask toTask(JobTaskSaveDTO input);

    /**
     * 原生更新只改配置，不改变运行类型、代码和调度状态
     *
     * @param input 更新参数
     * @param task  已存在任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "jobGroup", source = "jobGroup")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "author", source = "author")
    @Mapping(target = "alarmEmail", source = "alarmEmail")
    @Mapping(target = "scheduleType", source = "scheduleType")
    @Mapping(target = "scheduleConf", source = "scheduleConf")
    @Mapping(target = "misfireStrategy", source = "misfireStrategy")
    @Mapping(target = "executorRouteStrategy", source = "executorRouteStrategy")
    @Mapping(target = "executorHandler", source = "executorHandler")
    @Mapping(target = "executorParam", source = "executorParam")
    @Mapping(target = "executorBlockStrategy", source = "executorBlockStrategy")
    @Mapping(target = "executorTimeout", source = "executorTimeout")
    @Mapping(target = "executorFailRetryCount", source = "executorFailRetryCount")
    @Mapping(target = "childJobId", source = "childJobId")
    void update(JobTaskSaveDTO input, @MappingTarget JobTask task);

    /**
     * 把 OpenAPI 新增请求转成保存参数，ID 由库生成，子任务不经 OpenAPI 设置
     *
     * @param request 官方新增任务请求
     * @return {@link JobTaskSaveDTO} 保存参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "childJobId", ignore = true)
    @Mapping(target = "version", ignore = true)
    JobTaskSaveDTO toSaveDTO(JobAddRequest request);

    /**
     * 把 OpenAPI 更新请求转成保存参数，分组固定为调用方分组，子任务不经 OpenAPI 设置
     *
     * @param request  官方更新任务请求
     * @param jobGroup 调用方分组 ID
     * @return {@link JobTaskSaveDTO} 保存参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Mapping(target = "jobGroup", source = "jobGroup")
    @Mapping(target = "childJobId", ignore = true)
    @Mapping(target = "version", ignore = true)
    JobTaskSaveDTO toSaveDTO(JobUpdateRequest request, Integer jobGroup);

    /**
     * 把 OpenAPI 触发请求转成触发参数
     *
     * @param request 官方触发请求
     * @return {@link JobTaskTriggerDTO} 本次触发的执行参数和地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobTaskTriggerDTO toTriggerDTO(JobTriggerRequest request);
}
