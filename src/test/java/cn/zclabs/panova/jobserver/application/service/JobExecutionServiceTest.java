/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionClearDTO;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionQueryDTO;
import cn.zclabs.panova.jobserver.application.exception.JobOutcomeUnknownException;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.application.port.JobExecutionControlPort;
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import com.xxl.job.core.context.XxlJobContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.infrastructure.persistence.repository.JobExecutionRepositoryImpl;
import cn.zclabs.panova.jobserver.infrastructure.web.JobGlobalExceptionHandler;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证执行记录查询、终止重入保护与按历史归属清理行为
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobExecutionServiceTest {

    @BeforeEach
    void setupScope() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobDataScopeHolder.set(new JobScopeHeader(resource, resource, resource, true));
    }

    @AfterEach
    void clearScope() {
        JobDataScopeHolder.clear();
    }

    @Test
    void uncertainKillPropagatesUnknownWithoutReissuingCommand() {
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobExecutionControlPort control = mock(JobExecutionControlPort.class);
        JobExecution execution = new JobExecution();
        execution.setId(9L);
        execution.setJobId(7);
        execution.setJobGroup(3);
        execution.setTriggerCode(XxlJobContext.HANDLE_CODE_SUCCESS);
        when(access.requireKillableExecution(9L)).thenReturn(execution);
        doThrow(new JobOutcomeUnknownException()).when(control).kill(execution, 7);
        JobExecutionService service = new JobExecutionService(
            mock(JobExecutionRepository.class), mock(JobExecutorRepository.class), access, control);

        assertThrows(JobOutcomeUnknownException.class, () -> service.kill(9L));

        verify(control, times(1)).kill(execution, 7);
    }

    private static JobExecutionQueryDTO queryForTask() {
        JobExecutionQueryDTO query = new JobExecutionQueryDTO();
        query.setJobGroup(3);
        query.setJobId(7);
        query.setLogStatus(-1);
        return query;
    }

    @Test
    void deletedTaskHistoryUsesRequestedAuthorizedGroupForPageAndClear() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        when(executions.findPage(any(JobExecutionQueryDTO.class))).thenReturn(RPage.of(1, 20, 0, List.of()));
        when(executions.findClearIds(3, 7, null, 0)).thenReturn(List.of());
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        JobExecutionService service = new JobExecutionService(executions, mock(JobExecutorRepository.class),
            guard, mock(JobExecutionControlPort.class));

        var page = service.page(queryForTask());
        service.clear(new JobExecutionClearDTO(3, 7, 9));

        assertEquals(0, page.total());
        verify(executions).findClearIds(3, 7, null, 0);
        verifyNoInteractions(tasks);
    }

    @Test
    void movedTaskHistoryStillUsesOriginalGroupForPageAndClear() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        JobTask moved = new JobTask();
        moved.setId(7);
        moved.setJobGroup(4);
        when(tasks.findById(7)).thenReturn(null);
        when(executions.findPage(any(JobExecutionQueryDTO.class))).thenReturn(RPage.of(1, 20, 0, List.of()));
        when(executions.findClearIds(3, 7, null, 0)).thenReturn(List.of());
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        JobExecutionService service = new JobExecutionService(executions, mock(JobExecutorRepository.class),
            guard, mock(JobExecutionControlPort.class));

        service.page(queryForTask());
        service.clear(new JobExecutionClearDTO(3, 7, 9));

        verify(executions).findClearIds(3, 7, null, 0);
        verify(tasks, never()).findById(7);
    }

    @Test
    void detailRejectsRowsExcludedByDataScope() {
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        when(executions.findVOById(9L)).thenReturn(null);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        JobExecutionService service = new JobExecutionService(executions, mock(JobExecutorRepository.class),
            guard, mock(JobExecutionControlPort.class));

        assertThrows(BizException.class, () -> service.get(9L));

        verify(executions, times(1)).findVOById(9L);
        verify(executions, never()).findById(9L);
    }

    @Test
    void completedHistoryCannotKillCurrentTaskThread() {
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobExecutionControlPort control = mock(JobExecutionControlPort.class);
        JobExecution execution = new JobExecution();
        execution.setId(9L);
        execution.setJobId(7);
        execution.setTriggerCode(XxlJobContext.HANDLE_CODE_SUCCESS);
        execution.setHandleCode(XxlJobContext.HANDLE_CODE_SUCCESS);
        when(access.requireKillableExecution(9L)).thenReturn(execution);
        JobExecutionService service = new JobExecutionService(mock(JobExecutionRepository.class),
            mock(JobExecutorRepository.class), access, control);

        assertThrows(BizException.class, () -> service.kill(9L));

        verifyNoInteractions(control);
    }

    @Test
    void invalidExecutionRangeReturnsLocalizedBadRequestBeforeQuery() {
        JobExecutionRepository repository = new JobExecutionRepositoryImpl(null, null, null);
        JobExecutionQueryDTO query = new JobExecutionQueryDTO();
        for (String range : List.of("bad", "bad - date", "2026-02-30 00:00:00 - 2026-03-01 00:00:00",
            "2026-03-02 00:00:00 - 2026-03-01 00:00:00", "2026-03-01 00:00:00 - 2026-03-02 00:00:00x")) {
            query.setFilterTime(range);
            BizException ex = assertThrows(BizException.class, () -> repository.findPage(query));
            assertEquals(400, new JobGlobalExceptionHandler().handleBizException(ex).getStatusCode().value());
            assertEquals("请重新选择执行时间范围，开始时间不能晚于结束时间", ServerI18nUtils.getMessage(ex, Locale.CHINA));
            assertEquals("Select a valid execution time range. The start must not be later than the end.",
                ServerI18nUtils.getMessage(ex, Locale.US));
        }
    }
}
