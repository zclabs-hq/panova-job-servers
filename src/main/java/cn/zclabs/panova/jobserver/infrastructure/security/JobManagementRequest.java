/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.security;

import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import jakarta.validation.Valid;

/**
 * 内部管理请求，主应用在转发时填入范围，控制器调用服务前绑定，请求结束由令牌拦截器清理
 *
 * @param scope 当前用户的资源读写范围
 * @param payload 业务参数，无参数操作可省略
 * @param <T> 对应管理操作的参数类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobManagementRequest<T>(JobScopeHeader scope, @Valid T payload) {

    /**
     * 即使业务操作没有参数，也必须携带数据范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void bindScope() {
        if (scope == null) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        JobDataScopeHolder.set(scope);
    }

    /**
     * 绑定数据范围后读取必填的业务参数
     *
     * @return {@code T} 已通过校验的业务参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public T bindScopeAndGetPayload() {
        bindScope();
        if (payload == null) {
            throw BizException.of(ResultCode.BAD_REQUEST);
        }
        return payload;
    }
}
