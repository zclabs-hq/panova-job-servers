/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.protocol;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.web.JobGlobalExceptionHandler;
import com.xxl.job.core.constant.Const;
import com.xxl.job.core.openapi.admin.dto.CallbackRequest;
import com.xxl.job.core.openapi.admin.dto.JobOperateRequest;
import com.xxl.tool.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 协议错误仍返回 XXL-JOB Response，不能被调度服务全局 R 格式替代
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class JobProtocolControllerTest {

    /**
     * 只装载协议控制器的 MVC 测试入口
     */
    private MockMvc mvc;

    /**
     * 协议请求使用的执行器应用名
     */
    private static final String APP_NAME = "example-job";

    /**
     * 该执行器分组的通信令牌
     */
    private static final String ACCESS_TOKEN = "protocol-token";

    /**
     * 验证错误分支未调用回调与注册处理
     */
    private JobAdminBizImpl adminBiz;

    /**
     * 验证任务 OpenAPI 派发
     */
    private JobAdminJobBizImpl adminJobBiz;

    /**
     * 通过令牌校验的调用方分组
     */
    private JobExecutorDO executor;

    /**
     * 使用独立的协议 Controller 装配 MVC，不启动调度线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @BeforeEach
    void setUp() {
        adminBiz = mock(JobAdminBizImpl.class);
        adminJobBiz = mock(JobAdminJobBizImpl.class);
        executor = new JobExecutorDO();
        executor.setId(3);
        executor.setAppName(APP_NAME);
        executor.setAccessToken(ACCESS_TOKEN);
        when(adminBiz.authenticate(APP_NAME, ACCESS_TOKEN)).thenReturn(executor);
        mvc = MockMvcBuilders.standaloneSetup(new JobProtocolController(adminBiz, adminJobBiz)).build();
    }

    /**
     * 方法、正文、应用名与令牌、未知动作的检查顺序与原生入口一致
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void keepsNativeValidationOrderAndShape() throws Exception {
        mvc.perform(get("/job-admin/api/callback").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, HttpMethod not support."))
            .andExpect(jsonPath("$.message").doesNotExist());
        mvc.perform(post("/job-admin/api/callback").contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, requestBody empty."));
        mvc.perform(post("/job-admin/api/registry").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, accessToken or appname is empty."));
        mvc.perform(post("/job-admin/api/registry").header(Const.XXL_JOB_ACCESS_TOKEN, ACCESS_TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, accessToken or appname is empty."));
        mvc.perform(post("/job-admin/api/registry").header(Const.XXL_JOB_ACCESS_TOKEN, "wrong")
                .header(Const.XXL_JOB_APPNAME, APP_NAME)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, accessToken or appname invalid."));
        mvc.perform(withHeaders(post("/job-admin/api/unknown"))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value("invalid request, uri-mapping(unknown) not found."));
        verify(adminBiz, never()).registry(any(), any());
        verifyNoInteractions(adminJobBiz);
    }

    /**
     * 非法 JSON 仍进入原生解析异常分支
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void malformedJsonReturnsNativeFailure() throws Exception {
        mvc.perform(withHeaders(post("/job-admin/api/registry"))
                .contentType(MediaType.APPLICATION_JSON).content("{invalid"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.startsWith("openapi invoke error: ")))
            .andExpect(jsonPath("$.message").doesNotExist());
        verify(adminBiz, never()).registry(any(), any());
    }

    /**
     * 请求体转换在协议方法调用前失败时，本地异常处理先于全局处理器写出原生 JSON
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void bindingFailureStaysNativeWithGlobalAdvicePresent() throws Exception {
        StringHttpMessageConverter brokenBodyReader = new StringHttpMessageConverter() {
            @Override
            protected String readInternal(Class<? extends String> type, HttpInputMessage input)
                throws HttpMessageNotReadableException {
                throw new HttpMessageNotReadableException("binding rejected", input);
            }
        };
        MockMvc withGlobalAdvice = MockMvcBuilders.standaloneSetup(new JobProtocolController(adminBiz, adminJobBiz))
            .setControllerAdvice(new JobGlobalExceptionHandler())
            .setMessageConverters(brokenBodyReader)
            .build();

        withGlobalAdvice.perform(withHeaders(post("/job-admin/api/registry"))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_PLAIN)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("binding rejected")))
            .andExpect(jsonPath("$.message").doesNotExist());
        verifyNoInteractions(adminBiz, adminJobBiz);
    }

    /**
     * 回调正文按 3.5.0 的 callbackList 包装解析，长整型日志 ID 完整透传
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void callbackListKeepsNativePayload() throws Exception {
        when(adminBiz.callback(eq(executor), any())).thenReturn(Response.ofSuccess("accepted"));
        mvc.perform(withHeaders(post("/job-admin/api/callback"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"callbackList\":[{\"logId\":9007199254740993,\"logDateTim\":1730393200000,"
                    + "\"handleCode\":200,\"handleMsg\":\"done\"}]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").value("accepted"));

        ArgumentCaptor<CallbackRequest> callbacks = ArgumentCaptor.forClass(CallbackRequest.class);
        verify(adminBiz).callback(eq(executor), callbacks.capture());
        assertThat(callbacks.getValue().getCallbackList()).hasSize(1);
        assertThat(callbacks.getValue().getCallbackList().getFirst().getLogId()).isEqualTo(9_007_199_254_740_993L);
    }

    /**
     * 任务 OpenAPI 动作携带调用方分组派发
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void jobOpenApiDispatchesWithCallerGroup() throws Exception {
        when(adminJobBiz.startJob(eq(executor), any())).thenReturn(Response.ofSuccess());
        mvc.perform(withHeaders(post("/job-admin/api/startJob"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"id\":11}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<JobOperateRequest> request = ArgumentCaptor.forClass(JobOperateRequest.class);
        verify(adminJobBiz).startJob(eq(executor), request.capture());
        assertThat(request.getValue().getId()).isEqualTo(11);
    }

    /**
     * 标准 Jackson 序列化下，原生 Response 的空值、文本和数字形状保持可读
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void jsonMapperKeepsNativeResponseFields() {
        JsonMapper mapper = JsonMapper.builder().build();

        String success = mapper.writeValueAsString(Response.ofSuccess("accepted"));
        String empty = mapper.writeValueAsString(Response.ofSuccess());
        String numeric = mapper.writeValueAsString(Response.ofSuccess(17));
        String failed = mapper.writeValueAsString(Response.ofFail("invalid request, accessToken or appname invalid."));

        assertThat(success).contains("\"code\":200", "\"msg\":", "\"data\":\"accepted\"")
            .doesNotContain("\"message\":");
        assertThat(empty).contains("\"data\":null");
        assertThat(numeric).contains("\"data\":17");
        assertThat(failed).contains("\"msg\":\"invalid request, accessToken or appname invalid.\"")
            .doesNotContain("\"message\":");
    }

    /**
     * 附加合法的应用名与令牌请求头
     *
     * @param request MVC 请求构造器
     * @return {@link MockHttpServletRequestBuilder} 附加请求头后的构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static MockHttpServletRequestBuilder withHeaders(MockHttpServletRequestBuilder request) {
        return request.header(Const.XXL_JOB_ACCESS_TOKEN, ACCESS_TOKEN).header(Const.XXL_JOB_APPNAME, APP_NAME);
    }
}
