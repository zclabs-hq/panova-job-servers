/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.execution;


/**
 * 任务执行记录
 *
 * @param id                     执行记录 ID
 * @param jobGroup               执行器分组 ID
 * @param jobId                  任务 ID
 * @param executorAddress        执行器地址
 * @param executorHandler        任务处理器名称
 * @param executorParam          执行参数
 * @param executorShardingParam  分片参数
 * @param executorFailRetryCount 失败重试次数
 * @param triggerTime            触发时间
 * @param triggerCode            触发结果码
 * @param triggerMsg             触发说明
 * @param handleTime             处理时间
 * @param handleCode             处理结果码
 * @param handleMsg              处理说明
 * @param alarmStatus            告警状态
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobExecutionVO(Long id, Integer jobGroup, Integer jobId, String executorAddress,
                             String executorHandler, String executorParam, String executorShardingParam,
                             Integer executorFailRetryCount, String triggerTime, Integer triggerCode,
                             String triggerMsg, String handleTime, Integer handleCode, String handleMsg,
                             Integer alarmStatus) {
}
