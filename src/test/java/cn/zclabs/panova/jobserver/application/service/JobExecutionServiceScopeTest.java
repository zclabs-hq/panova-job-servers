/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.application.port.JobExecutionControlPort;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogGroupVO;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证执行日志查询范围对现存与历史分组名称的合并及多语言文案
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobExecutionServiceScopeTest {

    @BeforeEach
    void initLocale() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void clearLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void scopedQueriesKeepDeletedHistoryAndCurrentGroupNames() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        when(executors.findLogScopeGroups(null)).thenReturn(List.of(new JobLogGroupVO(4, "Current")));
        when(executions.findHistoricalGroupIds(null)).thenReturn(List.of(3, 4));

        var scope = new JobExecutionService(executions, executors,
            mock(JobResourceAccessGuard.class), mock(JobExecutionControlPort.class)).getScope();

        assertTrue(scope.allGroups());
        assertEquals(List.of(new JobLogGroupVO(3, "执行器 3（历史记录）"), new JobLogGroupVO(4, "Current")),
            scope.groups());
        verify(executors).findLogScopeGroups(null);
        verify(executions).findHistoricalGroupIds(null);
    }

    @Test
    void allAccessibleHistoryUsesLocalizedDeletedNames() {
        LocaleContextHolder.setLocale(Locale.US);
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        when(executors.findLogScopeGroups(null)).thenReturn(List.of(new JobLogGroupVO(7, "Current")));
        when(executions.findHistoricalGroupIds(null)).thenReturn(List.of(3));

        var scope = new JobExecutionService(executions, executors,
            mock(JobResourceAccessGuard.class), mock(JobExecutionControlPort.class)).getScope();

        assertTrue(scope.allGroups());
        assertEquals(List.of(new JobLogGroupVO(3, "Executor 3 (history)"), new JobLogGroupVO(7, "Current")),
            scope.groups());
        verify(executors).findLogScopeGroups(null);
        verify(executions).findHistoricalGroupIds(null);
    }
}
