/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.repository;

import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobDailyReportMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 执行日报的全量读取只在存在作用域且具备 {@code job.execution} 全量 READ 时放行；缺失范围时拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-26
 */
class JobDailyReportRepositoryImplTest {

    /**
     * 日报 Mapper，区分全量与按范围的查询
     */
    private final JobDailyReportMapper mapper = mock(JobDailyReportMapper.class);

    /**
     * 被测仓储
     */
    private final JobDailyReportRepositoryImpl repository =
        new JobDailyReportRepositoryImpl(mapper, mock(JobPersistenceAssembler.class));

    @AfterEach
    void tearDown() {
        JobDataScopeHolder.clear();
    }

    @Test
    void unscopedOrMissingContextIsDenied() {
        JobDataScopeHolder.clear();
        BizException missing = assertThrows(BizException.class, repository::findTotal);
        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED, missing.getResultCode());

        JobDataScopeHolder.runUnscoped(() -> {
            BizException unscoped = assertThrows(BizException.class, repository::findTotal);
            assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED, unscoped.getResultCode());
        });
        verifyNoInteractions(mapper);
    }

    @Test
    void headerWithAllExecutionReadReadsWholeReport() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobDataScopeHolder.set(new JobScopeHeader(resource, resource, resource, true));

        repository.findTotal();

        verify(mapper).selectLogReportTotal();
        verify(mapper, never()).selectScopedTotal();
    }

    @Test
    void headerWithoutAllExecutionReadReadsScopedReport() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ScopeRule none = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.NONE, List.of());
        JobDataScopeHolder.set(new JobScopeHeader(
            new JobScopeHeader.ResourceScope(all, all),
            new JobScopeHeader.ResourceScope(all, all),
            new JobScopeHeader.ResourceScope(none, none),
            false));

        repository.findTotal();

        verify(mapper).selectScopedTotal();
        verify(mapper, never()).selectLogReportTotal();
    }
}
