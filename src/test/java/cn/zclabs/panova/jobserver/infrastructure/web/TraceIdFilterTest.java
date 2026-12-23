/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 {@link TraceIdFilter} 对合法 traceId 的透传、非法入站头拦截以及 MDC 清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class TraceIdFilterTest {

    /**
     * 被测过滤器实例
     */
    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void cleanupMdc() {
        MDC.clear();
    }

    @Test
    void propagatesValidInboundTraceIdAndCleansMdc() throws Exception {
        String validTraceId = "0123456789abcdef0123456789abcdef";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, validTraceId);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedMdc = new AtomicReference<>();
        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        assertEquals(validTraceId, observedMdc.get());
        assertEquals(validTraceId, response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
        assertNull(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));
    }

    @Test
    void replacesInvalidOrMissingTraceIdWithCompactUuid() throws Exception {
        String injected = "bad\ntrace-id";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, injected);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedMdc = new AtomicReference<>();
        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        String actual = observedMdc.get();
        assertNotEquals(injected, actual);
        assertTrue(actual != null && actual.matches("^[0-9a-f]{32}$"));
        assertEquals(actual, response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
        assertNull(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));
    }
}
