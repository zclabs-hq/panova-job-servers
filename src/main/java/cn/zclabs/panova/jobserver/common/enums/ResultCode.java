/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.enums;

import lombok.Getter;

/**
 * 调度中心的失败业务码，与主应用使用相同的五位编码规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Getter
public enum ResultCode {

    /**
     * 请求参数错误
     */
    BAD_REQUEST(40000, "common.bad-request"),

    /**
     * 数据版本过期或并发写入冲突
     */
    CONCURRENT_UPDATE(40008, "common.data.concurrent-update"),

    /**
     * 内部调用令牌缺失或未授权
     */
    UNAUTHORIZED(40101, "auth.session.unauthorized"),

    /**
     * 禁止访问
     */
    FORBIDDEN(40300, "common.forbidden"),

    /**
     * 操作权限不足
     */
    API_PERMISSION_DENIED(40301, "common.permission.api-denied"),

    /**
     * 当前数据范围无法满足本次操作
     */
    DATA_SCOPE_RUNTIME_DENIED(40321, "system.data-scope.runtime.denied"),

    /**
     * 资源不存在
     */
    NOT_FOUND(40400, "common.not-found"),

    /**
     * 内部服务异常
     */
    INTERNAL_ERROR(50000, "common.internal-error"),

    /**
     * 执行器终止命令或状态回写结果待确认
     */
    JOB_KILL_OUTCOME_UNKNOWN(50010, "job.management.pending");

    /**
     * 业务状态码
     */
    private final int code;

    /**
     * 默认消息键
     */
    private final String messageKey;

    /**
     * 构造业务状态码
     *
     * @param code       状态码
     * @param messageKey 消息键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    ResultCode(int code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }
}
