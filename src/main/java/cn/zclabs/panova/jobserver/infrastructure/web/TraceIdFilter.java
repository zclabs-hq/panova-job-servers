/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.web;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 接收并透传请求链路 {@code X-Trace-Id} 至响应头与 Logback MDC，防止空值或非法输入污染日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    /**
     * 跨服务透传链路追踪标识的请求头与响应头名称
     */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /**
     * 写入 Logback MDC 的键名，与 {@code logback-spring.xml} 中的 {@code %X{traceId}} 对齐
     */
    public static final String TRACE_ID_MDC_KEY = "traceId";

    /**
     * 只接受 32 位小写十六进制字符，防止通过请求头注入换行或控制字符
     */
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[0-9a-f]{32}$");

    /**
     * 首轮请求分派确定的追踪标识属性名，ASYNC 与 ERROR 分派直接复用
     */
    private static final String TRACE_ID_ATTRIBUTE = TraceIdFilter.class.getName() + ".TRACE_ID";

    /**
     * 提取或生成合法 traceId，写入响应头和 MDC，并在请求结束时强制清理
     *
     * @param request     HTTP 请求
     * @param response    HTTP 响应
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 处理异常
     * @throws IOException      IO 读写异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Override
    @NullMarked
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        String traceId = getOrCreateTraceId(request);
        if (!response.isCommitted()) {
            response.setHeader(TRACE_ID_HEADER, traceId);
        }
        MDC.put(TRACE_ID_MDC_KEY, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID_MDC_KEY);
        }
    }

    /**
     * ASYNC 分派同样进入过滤器，确保异步回调阶段日志保留 traceId
     *
     * @return {@code boolean} 固定 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    /**
     * ERROR 分派同样进入过滤器，确保错误处理阶段日志保留 traceId
     *
     * @return {@code boolean} 固定 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * 优先复用同一请求的属性缓存；首轮分派时校验入站请求头，不合法则生成新值
     *
     * @param request HTTP 请求
     * @return {@link String} 32 位小写十六进制 traceId
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static String getOrCreateTraceId(HttpServletRequest request) {
        if (request.getAttribute(TRACE_ID_ATTRIBUTE) instanceof String cached && StringUtils.isNotBlank(cached)) {
            return cached;
        }
        String inbound = StringUtils.trimToEmpty(request.getHeader(TRACE_ID_HEADER));
        String traceId = TRACE_ID_PATTERN.matcher(inbound).matches()
            ? inbound
            : UUID.randomUUID().toString().replace(Chars.PLACEHOLDER, Chars.EMPTY);
        request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        return traceId;
    }
}
