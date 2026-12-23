/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssemblerImpl;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.complete.JobCompleter;
import com.xxl.job.core.openapi.executor.ExecutorBiz;
import com.xxl.job.core.openapi.executor.dto.KillRequest;
import com.xxl.job.core.openapi.executor.dto.LogData;
import com.xxl.job.core.openapi.executor.dto.LogRequest;
import com.xxl.tool.response.Response;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JobExecutionControlAdapterTest {

    @Test
    void concurrentCompletionPreservesHistoryAndDoesNotReportKillAsCompleted() throws Exception {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        JobCompleter completer = mock(JobCompleter.class);
        ExecutorBiz executor = mock(ExecutorBiz.class);
        when(lifecycle.getJobCompleter()).thenReturn(completer);
        when(executor.kill(any(KillRequest.class))).thenReturn(Response.ofSuccess());
        when(completer.complete(any())).thenReturn(0);
        JobExecutorDO group = groupOf(lifecycle);
        JobExecution execution = execution();
        JobExecutionControlAdapter adapter = new JobExecutionControlAdapter(new JobPersistenceAssemblerImpl());

        try (MockedStatic<JobSchedulerLifecycle> scheduler = mockStatic(JobSchedulerLifecycle.class)) {
            scheduler.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            scheduler.when(() -> JobSchedulerLifecycle.getExecutorBiz("http://executor", group)).thenReturn(executor);

            BizException exception = assertThrows(BizException.class, () -> adapter.kill(execution, 7));

            assertEquals("job.management.kill-not-running", exception.getMessageKey());
            verify(completer).complete(any());
        }
    }

    @Test
    void readTailSendsLogIdBeforeTriggerTime() throws Exception {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        ExecutorBiz executor = mock(ExecutorBiz.class);
        when(executor.log(any(LogRequest.class))).thenReturn(Response.ofSuccess(new LogData(1, 3, "done", true)));
        JobExecutorDO group = groupOf(lifecycle);
        JobExecution execution = execution();
        execution.setTriggerTime(new Date(1_730_393_200_000L));
        JobExecutionControlAdapter adapter = new JobExecutionControlAdapter(new JobPersistenceAssemblerImpl());

        try (MockedStatic<JobSchedulerLifecycle> scheduler = mockStatic(JobSchedulerLifecycle.class)) {
            scheduler.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            scheduler.when(() -> JobSchedulerLifecycle.getExecutorBiz("http://executor", group)).thenReturn(executor);

            JobLogTailVO tail = adapter.readTail(execution, 1);

            ArgumentCaptor<LogRequest> request = ArgumentCaptor.forClass(LogRequest.class);
            verify(executor).log(request.capture());
            assertEquals(9L, request.getValue().getLogId());
            assertEquals(1_730_393_200_000L, request.getValue().getLogDateTime());
            assertEquals(1, request.getValue().getFromLineNum());
            assertEquals(3, tail.toLineNum());
        }
    }

    @Test
    void killWithoutGroupFailsBeforeSendingCommand() {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        when(lifecycle.getJobExecutorMapper()).thenReturn(mock(JobExecutorMapper.class));
        JobExecutionControlAdapter adapter = new JobExecutionControlAdapter(new JobPersistenceAssemblerImpl());

        try (MockedStatic<JobSchedulerLifecycle> scheduler = mockStatic(JobSchedulerLifecycle.class)) {
            scheduler.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);

            BizException exception = assertThrows(BizException.class, () -> adapter.kill(execution(), 7));

            assertEquals("job.management.kill-failed", exception.getMessageKey());
        }
    }

    private static JobExecution execution() {
        JobExecution execution = new JobExecution();
        execution.setId(9L);
        execution.setJobId(7);
        execution.setJobGroup(3);
        execution.setExecutorAddress("http://executor");
        return execution;
    }

    private static JobExecutorDO groupOf(JobSchedulerLifecycle lifecycle) {
        JobExecutorDO group = new JobExecutorDO();
        group.setId(3);
        group.setAppName("example-job");
        group.setAccessToken("group-token");
        JobExecutorMapper mapper = mock(JobExecutorMapper.class);
        when(mapper.selectById(3)).thenReturn(group);
        when(lifecycle.getJobExecutorMapper()).thenReturn(mapper);
        return group;
    }
}
