/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller;

import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorSaveDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskQueryDTO;
import cn.zclabs.panova.jobserver.application.exception.JobOutcomeUnknownException;
import cn.zclabs.panova.jobserver.application.service.JobCodeService;
import cn.zclabs.panova.jobserver.application.service.JobExecutionService;
import cn.zclabs.panova.jobserver.application.service.JobExecutorService;
import cn.zclabs.panova.jobserver.application.service.JobOverviewService;
import cn.zclabs.panova.jobserver.application.service.JobTaskService;
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.security.InternalTokenInterceptor;
import cn.zclabs.panova.jobserver.infrastructure.web.JobGlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 内部管理接口 POST 契约、分组详情与并发异常映射测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobManagementPostContractTest {

    /**
     * 请求绑定和 HTTP 方法验证入口
     */
    private MockMvc mvc;

    /**
     * 捕获任务查询、预览与删除参数
     */
    private JobTaskService tasks;

    /**
     * 捕获日志续读行号
     */
    private JobExecutionService executions;

    /**
     * 捕获趋势时间范围
     */
    private JobOverviewService overview;

    /**
     * 捕获执行器字段绑定并返回分组读模型
     */
    private JobExecutorService executors;

    @BeforeEach
    void setUp() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        tasks = mock(JobTaskService.class);
        executions = mock(JobExecutionService.class);
        overview = mock(JobOverviewService.class);
        executors = mock(JobExecutorService.class);
        JobServerProperties properties = new JobServerProperties();
        properties.setInternalToken("management-test");
        mvc = MockMvcBuilders.standaloneSetup(new JobTaskController(tasks),
            new JobExecutorController(executors), new JobExecutionController(executions),
            new JobCodeController(mock(JobCodeService.class)), new JobOverviewController(overview))
            .setControllerAdvice(new JobGlobalExceptionHandler())
            .defaultRequest(post("/").header(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, "management-test"))
            .addInterceptors(new InternalTokenInterceptor(properties)).build();
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void allManagementActionsUsePostWithoutQueryParameters() {
        for (Class<?> controller : List.of(JobTaskController.class, JobExecutorController.class,
            JobExecutionController.class, JobCodeController.class, JobOverviewController.class)) {
            for (var method : controller.getDeclaredMethods()) {
                for (var annotation : method.getAnnotations()) {
                    if (annotation.annotationType().isAnnotationPresent(RequestMapping.class)) {
                        assertThat(annotation.annotationType()).isEqualTo(PostMapping.class);
                    }
                }
                for (var parameter : method.getParameters()) {
                    assertThat(parameter.isAnnotationPresent(RequestParam.class)).isFalse();
                }
            }
        }
    }

    @Test
    void taskPageBindsJsonAndRejectsGet() throws Exception {
        when(tasks.page(any(JobTaskQueryDTO.class))).thenAnswer(invocation -> {
            assertThat(JobDataScopeHolder.isScoped()).isTrue();
            return RPage.of(2, 30, 0, List.of());
        });
        mvc.perform(post("/job/management/jobs/page").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"pageNo\":2,\"pageSize\":30,\"jobGroup\":3,\"name\":\"probe\"}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(20000))
            .andExpect(jsonPath("$.message").value("success"))
            .andExpect(jsonPath("$.data.pageNo").value(2));
        ArgumentCaptor<JobTaskQueryDTO> query = ArgumentCaptor.forClass(JobTaskQueryDTO.class);
        verify(tasks).page(query.capture());
        assertThat(JobDataScopeHolder.current()).isNull();
        assertThat(query.getValue().getJobGroup()).isEqualTo(3);
        assertThat(query.getValue().getName()).isEqualTo("probe");
        assertThat(query.getValue().normalizedPageNo()).isEqualTo(2);
        assertThat(query.getValue().normalizedPageSize()).isEqualTo(30);
        MockMvc withoutAdvice = MockMvcBuilders.standaloneSetup(new JobTaskController(tasks))
            .defaultRequest(post("/").header(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, "management-test"))
            .addInterceptors(new InternalTokenInterceptor(properties())).build();
        withoutAdvice.perform(get("/job/management/jobs/page")).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/job/management/jobs/page").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"pageNo\":0}}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void previewChartAndTailBindJsonBodies() throws Exception {
        when(tasks.listNextTimes("FIX_RATE", "60")).thenReturn(List.of());
        when(executions.getTail(11L, 8)).thenReturn(new JobLogTailVO(8, 9, "line", true));
        mvc.perform(post("/job/management/jobs/next-time").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"scheduleType\":\"FIX_RATE\",\"scheduleConf\":\"60\"}}"))
            .andExpect(status().isOk());
        verify(tasks).listNextTimes("FIX_RATE", "60");
        mvc.perform(post("/job/management/overview/chart").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"startDate\":\"2026-10-01 00:00:00\",\"endDate\":\"2026-10-01 23:59:59\"}}"))
            .andExpect(status().isOk());
        verify(overview).getChart("2026-10-01 00:00:00", "2026-10-01 23:59:59");
        mvc.perform(post("/job/management/logs/11/tail").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"fromLineNum\":8}}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.logContent").value("line"));
        verify(executions).getTail(11L, 8);
    }

    @Test
    void executorDetailAndVersionContractWorkAndDeleteRequiresVersion() throws Exception {
        JobExecutorVO group = new JobExecutorVO(7, "example-job", "Example", 0, null, false, null, List.of(), 3);
        when(executors.page(any(JobExecutorQueryDTO.class))).thenReturn(RPage.of(1, 20, 1, List.of(group)));
        when(executors.get(7)).thenReturn(group);
        when(executors.create(any(JobExecutorSaveDTO.class))).thenReturn(77);
        mvc.perform(post("/job/management/groups/page").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"appname\":\"example-job\"}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.data[0].appname").value("example-job"))
            .andExpect(jsonPath("$.data.data[0].version").value(3))
            .andExpect(jsonPath("$.data.data[0].appName").doesNotExist());
        ArgumentCaptor<JobExecutorQueryDTO> query = ArgumentCaptor.forClass(JobExecutorQueryDTO.class);
        verify(executors).page(query.capture());
        assertThat(query.getValue().getAppName()).isEqualTo("example-job");

        mvc.perform(post("/job/management/groups/7").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(7))
            .andExpect(jsonPath("$.data.version").value(3));

        mvc.perform(post("/job/management/groups/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"appname\":\"example-job\",\"name\":\"Example\",\"addressType\":0,\"accessToken\":\"group-token\"}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").value(77));
        ArgumentCaptor<JobExecutorSaveDTO> input = ArgumentCaptor.forClass(JobExecutorSaveDTO.class);
        verify(executors).create(input.capture());
        assertThat(input.getValue().appName()).isEqualTo("example-job");

        mvc.perform(post("/job/management/groups/7/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false}}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40000));
        mvc.perform(post("/job/management/groups/7/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"version\":-1}}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40000));
        mvc.perform(post("/job/management/groups/7/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"version\":0}}"))
            .andExpect(status().isOk());
        verify(executors).remove(7, new JobVersionDTO(0));

        mvc.perform(post("/job/management/jobs/9/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false}}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40000));
        mvc.perform(post("/job/management/jobs/9/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"version\":2}}"))
            .andExpect(status().isOk());
        verify(tasks).remove(9, new JobVersionDTO(2));
    }

    @Test
    void concurrentFailuresMapTo40008WithLocalizedMessages() throws Exception {
        String body = "{\"scope\":{\"canUseExternalTriggerAddress\":false},\"payload\":{\"version\":0}}";
        doThrow(BizException.of(ResultCode.CONCURRENT_UPDATE)).when(executors).remove(eq(1), any(JobVersionDTO.class));
        mvc.perform(post("/job/management/groups/1/delete").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "zh-CN").content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40008))
            .andExpect(jsonPath("$.message").value("数据已被修改，请刷新后重试"));
        mvc.perform(post("/job/management/groups/1/delete").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "en-US").content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40008))
            .andExpect(jsonPath("$.message").value("This data has changed. Refresh and try again"));

        doThrow(new CannotAcquireLockException("40001"))
            .when(executors).remove(eq(2), any(JobVersionDTO.class));
        mvc.perform(post("/job/management/groups/2/delete").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "zh-CN").content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40008));

        for (String sqlState : List.of("40001", "40P01", "55P03")) {
            doThrow(new TransactionSystemException("commit failed", new SQLException("pg", sqlState)))
                .when(executors).remove(eq(3), any(JobVersionDTO.class));
            mvc.perform(post("/job/management/groups/3/delete").contentType(MediaType.APPLICATION_JSON)
                    .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40008));
        }

        doThrow(new TransactionSystemException("fail", new SQLException("no state")))
            .when(executors).remove(eq(4), any(JobVersionDTO.class));
        mvc.perform(post("/job/management/groups/4/delete").contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value(50000));

        doThrow(new DataAccessResourceFailureException("db down"))
            .when(executors).remove(eq(4), any(JobVersionDTO.class));
        mvc.perform(post("/job/management/groups/4/delete").contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value(50000));
    }

    @Test
    void uncertainKillRetainsExistingResultCode() throws Exception {
        doThrow(new JobOutcomeUnknownException()).when(executions).kill(11L);
        mvc.perform(post("/job/management/logs/11/kill").contentType(MediaType.APPLICATION_JSON).content("{\"scope\":{\"canUseExternalTriggerAddress\":false}}").header("Accept-Language", "zh-CN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(50010))
            .andExpect(jsonPath("$.message").value("暂无法确认任务是否已终止，请稍后刷新执行记录核对"));
        mvc.perform(post("/job/management/logs/11/kill").contentType(MediaType.APPLICATION_JSON).content("{\"scope\":{\"canUseExternalTriggerAddress\":false}}").header("Accept-Language", "en-US"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(50010))
            .andExpect(jsonPath("$.message")
                .value("Task termination could not be confirmed. Please refresh the execution records later to verify"));
    }

    private static JobServerProperties properties() {
        JobServerProperties properties = new JobServerProperties();
        properties.setInternalToken("management-test");
        return properties;
    }
}
