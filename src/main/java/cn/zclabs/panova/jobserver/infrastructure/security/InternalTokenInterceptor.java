/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.security;

import cn.zclabs.panova.jobserver.common.core.R;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;

/**
 * 保护调度端管理接口的内部密钥与数据范围拦截器
 * <p>
 * 强制校验 {@code X-Panova-Job-Internal-Token} 常量时间一致且非空，通过后由管理接口从 JSON 正文读取范围
 * 建立当前请求数据范围；请求结束后统一清理 {@link JobDataScopeHolder}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Component
@RequiredArgsConstructor
public class InternalTokenInterceptor implements HandlerInterceptor {

    /**
     * 主应用与调度端内网共享鉴权请求头
     */
    public static final String INTERNAL_TOKEN_HEADER = "X-Panova-Job-Internal-Token";

    /**
     * 服务端安全配置属性
     */
    private final JobServerProperties properties;

    /**
     * 拦截进入管理控制器的请求，验证内网共享密钥
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  目标处理器
     * @return {@code boolean} 内网共享密钥校验通过返回 true
     * @throws IOException 写出错误 JSON 响应失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                             @NonNull Object handler) throws IOException {
        String expectedToken = properties.getInternalToken();
        String providedToken = request.getHeader(INTERNAL_TOKEN_HEADER);
        if (!constantTimeEquals(providedToken, expectedToken)) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ResultCode.UNAUTHORIZED);
            return false;
        }

        return true;
    }

    /**
     * 请求完成后强制释放线程内的数据范围上下文
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  目标处理器
     * @param ex       异常对象，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Override
    public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                @NonNull Object handler, @Nullable Exception ex) {
        JobDataScopeHolder.clear();
    }

    /**
     * 使用常量时间比对内部共享密钥，任意一方为空均拒绝
     *
     * @param provided 请求头传入密钥
     * @param expected 服务端配置预期密钥
     * @return {@code boolean} 均非空白且逐字节一致时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean constantTimeEquals(String provided, String expected) {
        if (StringUtils.isBlank(provided) || StringUtils.isBlank(expected)) {
            return false;
        }
        return MessageDigest.isEqual(
            provided.getBytes(StandardCharsets.UTF_8),
            expected.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 写出统一 JSON 失败响应
     *
     * @param response   HTTP 响应
     * @param httpStatus HTTP 状态码
     * @param resultCode 业务结果码
     * @throws IOException 写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static void writeError(HttpServletResponse response, int httpStatus, ResultCode resultCode)
        throws IOException {
        response.setStatus(httpStatus);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String body = ServerUtils.toJson(R.fail(resultCode, ServerI18nUtils.getMessage(resultCode.getMessageKey())));
        response.getWriter().write(Objects.requireNonNullElse(body, "{}"));
    }
}
