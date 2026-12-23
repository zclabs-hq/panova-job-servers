/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;

/**
 * 统一响应对象，保持与主应用兼容的状态码与载荷格式
 *
 * @param code    业务状态码
 * @param data    响应数据
 * @param message 响应消息
 * @param success 请求是否成功
 * @param <T>     数据泛型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({"code", "data", "message", "success"})
public record R<T>(int code, T data, String message, boolean success) {

    /**
     * 成功响应的业务码
     */
    private static final int SUCCESS_CODE = 20000;

    /**
     * 构造无数据成功响应
     *
     * @param <T> 数据泛型
     * @return {@link R} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> R<T> ok() {
        return ok(null);
    }

    /**
     * 构造带数据成功响应
     *
     * @param data 响应数据
     * @param <T>  数据泛型
     * @return {@link R} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> R<T> ok(T data) {
        return new R<>(SUCCESS_CODE, data, "success", true);
    }

    /**
     * 构造失败响应
     *
     * @param message 错误消息
     * @param <T>     数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> R<T> fail(String message) {
        return fail(ResultCode.BAD_REQUEST, message);
    }

    /**
     * 使用指定业务码枚举构造失败响应
     *
     * @param resultCode 业务状态码
     * @param message    错误消息
     * @param <T>        数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> R<T> fail(ResultCode resultCode, String message) {
        return new R<>(resultCode.getCode(), null, message, false);
    }

    /**
     * 使用指定数值状态码构造失败响应
     *
     * @param code    数值状态码
     * @param message 错误消息
     * @param <T>     数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, null, message, false);
    }
}
