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
import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证内部共享密钥与数据范围透传拦截器的鉴权、上下文绑定和线程清理行为
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class InternalTokenInterceptorTest {

    /**
     * 测试共享密钥
     */
    private static final String TOKEN = "shared-internal-secret-token-for-test";

    @AfterEach
    void clearHolder() {
        JobDataScopeHolder.clear();
    }

    @Test
    void rejectsMissingBlankOrMismatchedInternalTokenWith401() throws Exception {
        JobServerProperties properties = new JobServerProperties();
        properties.setInternalToken(TOKEN);
        InternalTokenInterceptor interceptor = new InternalTokenInterceptor(properties);

        MockHttpServletRequest missing = new MockHttpServletRequest("POST", "/job/management/groups/list");
        MockHttpServletResponse missingResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(missing, missingResponse, new Object()));
        assertEquals(401, missingResponse.getStatus());
        assertTrue(missingResponse.getContentAsString().contains(String.valueOf(ResultCode.UNAUTHORIZED.getCode())));

        MockHttpServletRequest wrong = new MockHttpServletRequest("POST", "/job/management/groups/list");
        wrong.addHeader(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, "wrong-token");
        MockHttpServletResponse wrongResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(wrong, wrongResponse, new Object()));
        assertEquals(401, wrongResponse.getStatus());

        JobServerProperties blankProperties = new JobServerProperties();
        blankProperties.setInternalToken("");
        InternalTokenInterceptor failClosedInterceptor = new InternalTokenInterceptor(blankProperties);
        MockHttpServletRequest blankReq = new MockHttpServletRequest("POST", "/job/management/groups/list");
        blankReq.addHeader(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, "");
        MockHttpServletResponse blankResp = new MockHttpServletResponse();
        assertFalse(failClosedInterceptor.preHandle(blankReq, blankResp, new Object()));
        assertEquals(401, blankResp.getStatus());
    }

    @Test
    void rejectsMissingScopeBeforeServiceCall() {
        BizException error = assertThrows(BizException.class,
            () -> new JobManagementRequest<>(null, null).bindScope());
        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED.getCode(), error.getCode());
    }

    @Test
    void bindsScopeFromBodyAndClearsAfterCompletion() throws Exception {
        JobServerProperties properties = new JobServerProperties();
        properties.setInternalToken(TOKEN);
        InternalTokenInterceptor interceptor = new InternalTokenInterceptor(properties);

        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobScopeHeader header = new JobScopeHeader(resource, resource, resource, true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/job/management/jobs/page");
        request.addHeader(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        new JobManagementRequest<>(header, null).bindScope();
        assertNotNull(JobDataScopeHolder.current());
        assertTrue(JobDataScopeHolder.canUseExternalTriggerAddress());

        interceptor.afterCompletion(request, response, new Object(), null);
        assertNull(JobDataScopeHolder.current());
    }
}
