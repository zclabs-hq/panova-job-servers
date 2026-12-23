/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.dto.task;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.apache.commons.lang3.StringUtils;

/**
 * 新增或修改任务的字段
 *
 * @param id                     任务 ID，更新时以路径中的 ID 为准
 * @param jobGroup               执行器分组 ID
 * @param name                   任务名称
 * @param author                 负责人
 * @param alarmEmail             告警邮箱
 * @param scheduleType           调度类型
 * @param scheduleConf           Cron 表达式或固定间隔秒数
 * @param misfireStrategy        过期策略
 * @param executorRouteStrategy  路由策略
 * @param executorHandler        任务处理器名称
 * @param executorParam          执行参数
 * @param executorBlockStrategy  阻塞策略
 * @param executorTimeout        执行超时秒数
 * @param executorFailRetryCount 失败重试次数
 * @param glueType               任务运行类型
 * @param glueSource             代码正文
 * @param glueRemark             代码备注
 * @param childJobId             逗号分隔的子任务 ID
 * @param version                当前版本号，编辑时必传，新增或执行器 OpenAPI 更新时可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobTaskSaveDTO(Integer id, @NotNull @Min(1) Integer jobGroup,
                             @NotBlank String name, @NotBlank String author, String alarmEmail,
                             @NotBlank String scheduleType, String scheduleConf,
                             @NotBlank String misfireStrategy, @NotBlank String executorRouteStrategy,
                             String executorHandler, String executorParam,
                             @NotBlank String executorBlockStrategy, @Min(0) Integer executorTimeout,
                             @Min(0) Integer executorFailRetryCount, @NotBlank String glueType,
                             String glueSource, String glueRemark, String childJobId,
                             @Min(0) Integer version) {
    /**
     * 将空处理器名称补为空字符串，以兼容原生 GLUE 保存
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobTaskSaveDTO {
        executorHandler = StringUtils.defaultString(executorHandler);
    }
}
