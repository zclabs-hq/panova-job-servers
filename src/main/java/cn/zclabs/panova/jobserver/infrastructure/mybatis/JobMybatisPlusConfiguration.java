/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.mybatis;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeInnerInterceptor;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeFilterCompiler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 配置调度端 MyBatis-Plus 拦截器链：先执行数据范围过滤再执行分页
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Configuration(proxyBeanMethods = false)
public class JobMybatisPlusConfiguration {

    /**
     * 注册数据范围编译器
     *
     * @return {@link JobScopeFilterCompiler} 白名单范围编译器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    public JobScopeFilterCompiler jobScopeFilterCompiler() {
        return new JobScopeFilterCompiler();
    }

    /**
     * 注册数据范围过滤和 PostgreSQL 分页拦截器
     *
     * @param compiler 范围编译器
     * @return {@link MybatisPlusInterceptor} 拦截器链
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(JobScopeFilterCompiler compiler) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new JobDataScopeInnerInterceptor(compiler));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.POSTGRE_SQL));
        return interceptor;
    }
}
