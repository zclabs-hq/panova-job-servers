/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouteStrategyEnum;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouter;
import com.xxl.job.core.constant.ExecutorBlockStrategyEnum;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 已插入的执行记录遇到路由异常时必须转为明确失败，允许现有失败监控接管
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@ExtendWith(MockitoExtension.class)
class JobTriggerManagerFailureTest {

    @Mock
    private JobTaskMapper taskMapper;
    @Mock
    private JobExecutorMapper executorMapper;
    @Mock
    private JobExecutionMapper executionMapper;

    @Test
    void reusesAddressesOnlyUntilTheGroupIsOverridden() {
        JobExecutorDO group = new JobExecutorDO();
        group.setAddressList("http://one,http://two");
        var addresses = group.getRegistryList();
        assertThat(addresses).containsExactly("http://one", "http://two");
        assertThat(group.getRegistryList()).isSameAs(addresses);
        group.setAddressList("http://manual");
        assertThat(group.getRegistryList()).containsExactly("http://manual");
        group.setAddressList(null);
        assertThat(group.getRegistryList()).isNull();
    }

    @Test
    void recordsRouteExceptionAsTriggerFailureWithRetryMetadata() {
        JobTaskDO task = new JobTaskDO();
        task.setId(11);
        task.setJobGroup(1);
        task.setExecutorRouteStrategy(ExecutorRouteStrategyEnum.FIRST.name());
        task.setExecutorBlockStrategy(ExecutorBlockStrategyEnum.SERIAL_EXECUTION.name());
        task.setExecutorFailRetryCount(3);
        task.setGlueType("BEAN");
        task.setGlueUpdatetime(new Date());
        JobExecutorDO executor = new JobExecutorDO();
        executor.setAddressList("http://executor");
        when(taskMapper.selectById(11)).thenReturn(task);
        when(executorMapper.selectById(1)).thenReturn(executor);
        doAnswer(call -> {
            call.<JobExecutionDO>getArgument(0).setId(101L);
            return 1L;
        }).when(executionMapper).insert(any(JobExecutionDO.class));

        ExecutorRouter original = ExecutorRouteStrategyEnum.FIRST.getRouter();
        ExecutorRouter failing = new ExecutorRouter() {
            @Override
            public Response<String> route(TriggerRequest request, JobExecutorDO group) {
                throw new IllegalStateException("Injected route failure");
            }
        };
        ReflectionTestUtils.setField(ExecutorRouteStrategyEnum.FIRST, "router", failing);
        try {
            new JobTriggerManager(executionMapper, executorMapper, taskMapper)
                .trigger(11, TriggerTypeEnum.CRON, -1, null, null, null);
        } finally {
            ReflectionTestUtils.setField(ExecutorRouteStrategyEnum.FIRST, "router", original);
        }

        ArgumentCaptor<JobExecutionDO> result = ArgumentCaptor.forClass(JobExecutionDO.class);
        verify(executionMapper).updateTriggerInfo(result.capture());
        assertThat(result.getValue().getId()).isEqualTo(101L);
        assertThat(result.getValue().getTriggerCode()).isEqualTo(XxlJobContext.HANDLE_CODE_FAIL);
        assertThat(result.getValue().getHandleCode()).isZero();
        assertThat(result.getValue().getExecutorFailRetryCount()).isEqualTo(3);
        assertThat(result.getValue().getExecutorAddress()).isNull();
        assertThat(result.getValue().getTriggerMsg()).contains("错误", "执行器地址路由失败");
    }
}
