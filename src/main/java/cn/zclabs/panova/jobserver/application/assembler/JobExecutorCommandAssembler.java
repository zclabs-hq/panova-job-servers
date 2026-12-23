/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.assembler;

import cn.zclabs.panova.jobserver.common.mapstruct.JobMapStructConfiguration;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorSaveDTO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 将已校验的执行器分组输入转换为领域写模型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Mapper(config = JobMapStructConfiguration.class)
public interface JobExecutorCommandAssembler {

    /**
     * 不接受请求体指定的主键；ID 由路径或创建流程确定，更新时间和自动注册地址由用例填入
     *
     * @param input 分组输入
     * @return {@link JobExecutor} 分组写模型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "appName", source = "appName")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "addressType", source = "addressType")
    @Mapping(target = "addressList", source = "addressList")
    @Mapping(target = "accessToken", source = "accessToken")
    JobExecutor toExecutor(JobExecutorSaveDTO input);
}
