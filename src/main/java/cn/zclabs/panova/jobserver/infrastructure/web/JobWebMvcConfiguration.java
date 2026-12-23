/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.web;

import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerProperties;
import cn.zclabs.panova.jobserver.infrastructure.security.InternalTokenInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 调度服务 WebMVC 配置，挂载内部管理接口鉴权拦截器并绑定调度参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties({JobServerProperties.class, JobSchedulerProperties.class})
public class JobWebMvcConfiguration implements WebMvcConfigurer {

    /**
     * 管理端点内部令牌与数据范围拦截器
     */
    private final InternalTokenInterceptor internalTokenInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(internalTokenInterceptor)
            .addPathPatterns("/job/management/**");
    }
}
