/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 独立调度中心运行参数
 *
 * @param accessToken        默认执行器初始化令牌，调度端启动时写入尚未配置令牌的执行器分组
 * @param timeout            调用执行器的超时秒数
 * @param triggerPoolFastMax 快速派发线程数上限
 * @param triggerPoolSlowMax 慢速派发线程数上限
 * @param scheduleBatchSize  每轮扫描批次大小
 * @param logRetentionDays   数据库执行记录保留天数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@ConfigurationProperties(prefix = "panova.job.scheduler")
public record JobSchedulerProperties(String accessToken, int timeout, int triggerPoolFastMax,
                                     int triggerPoolSlowMax, int scheduleBatchSize, int logRetentionDays) {
}
