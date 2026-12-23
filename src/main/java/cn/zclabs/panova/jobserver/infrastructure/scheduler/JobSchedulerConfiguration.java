/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 注册独立于 Executor 的 Admin 调度参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobSchedulerProperties.class)
public class JobSchedulerConfiguration {
}
