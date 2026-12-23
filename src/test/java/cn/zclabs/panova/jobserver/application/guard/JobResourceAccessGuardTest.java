/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.guard;

import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 校验调度端资源访问守卫的数据范围、写回校验与分组外触发地址鉴权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobResourceAccessGuardTest {

    @BeforeEach
    void setupScope() {
        JobDataScopeHolder.set(scopeHeader(false));
    }

    @AfterEach
    void clearScope() {
        JobDataScopeHolder.clear();
    }

    @Test
    void historyUsesRecordedGroupButKillAlsoChecksCurrentTaskGroup() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobExecutionRepository executions = mock(JobExecutionRepository.class);
        JobExecution historical = new JobExecution();
        historical.setId(9L);
        historical.setJobId(5);
        historical.setJobGroup(3);
        JobTask movedTask = new JobTask();
        movedTask.setId(5);
        movedTask.setJobGroup(4);
        when(executions.findById(9L)).thenReturn(historical);
        when(tasks.findById(5)).thenReturn(movedTask);
        JobResourceAccessGuard guard = new JobResourceAccessGuard(executions,
            mock(JobExecutorRepository.class), tasks);

        assertEquals(historical, guard.requireExecution(9L));
        assertThrows(BizException.class, () -> guard.requireKillableExecution(9L));
        when(executions.findById(9L)).thenReturn(null);
        assertThrows(BizException.class, () -> guard.requireExecution(9L));
    }

    @Test
    void readableTaskDoesNotAuthorizeTriggerAndWriteScopeIsRestored() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobTask task = new JobTask();
        task.setId(7);
        when(tasks.findById(7)).thenAnswer(call -> JobDataScopeHolder.current().write() ? null : task);
        JobResourceAccessGuard guard = new JobResourceAccessGuard(mock(JobExecutionRepository.class),
            mock(JobExecutorRepository.class), tasks);

        assertEquals(task, guard.requireTask(7));
        assertThrows(BizException.class, () -> guard.requireWritableTask(7));
        assertTrue(JobDataScopeHolder.isScoped());
        assertEquals(false, JobDataScopeHolder.current().write());
    }

    @Test
    void triggerAddressOutsideGroupRequiresExternalAddressPrivilegeAndWritableGroup() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutor group = new JobExecutor();
        group.setId(3);
        group.setAddressList("http://10.0.0.1:9999, http://10.0.0.2:9999");
        boolean[] writable = {true};
        when(executors.findById(3)).thenAnswer(call ->
            JobDataScopeHolder.current() != null && JobDataScopeHolder.current().write() && !writable[0] ? null : group);
        JobResourceAccessGuard guard = new JobResourceAccessGuard(mock(JobExecutionRepository.class), executors,
            mock(JobTaskRepository.class));
        JobTask task = new JobTask();
        task.setId(7);
        task.setJobGroup(3);

        assertDoesNotThrow(() -> guard.checkTriggerAddress(task, null));
        assertDoesNotThrow(() -> guard.checkTriggerAddress(task, " http://10.0.0.2:9999 "));

        BizException denied = assertThrows(BizException.class,
            () -> guard.checkTriggerAddress(task, "http://10.0.0.1:9999,http://other:9999"));
        assertEquals(ResultCode.API_PERMISSION_DENIED, denied.getResultCode());

        JobDataScopeHolder.set(scopeHeader(true));
        assertDoesNotThrow(() -> guard.checkTriggerAddress(task, "http://other:9999"));
        writable[0] = false;
        BizException outOfScope = assertThrows(BizException.class,
            () -> guard.checkTriggerAddress(task, "http://other:9999"));
        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED, outOfScope.getResultCode());
        assertTrue(JobDataScopeHolder.isScoped());
    }

    @Test
    void executorOpenApiAddressOutsideGroupRequiresTheCurrentGroupToken() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutor group = new JobExecutor();
        group.setId(3);
        group.setAddressList("http://10.0.0.1:9999");
        group.setAccessToken("token-new");
        when(executors.findById(3)).thenReturn(group);
        JobResourceAccessGuard guard = new JobResourceAccessGuard(mock(JobExecutionRepository.class), executors,
            mock(JobTaskRepository.class));
        String stale = ServerUtils.sha256Hex("token-old");
        String current = ServerUtils.sha256Hex("token-new");

        assertDoesNotThrow(() -> guard.checkExecutorTriggerAddress(3, stale, " "));
        assertDoesNotThrow(() -> guard.checkExecutorTriggerAddress(3, stale, "http://10.0.0.1:9999"));
        BizException denied = assertThrows(BizException.class,
            () -> guard.checkExecutorTriggerAddress(3, stale, "http://other:9999"));
        assertEquals(ResultCode.API_PERMISSION_DENIED, denied.getResultCode());
        assertDoesNotThrow(() -> guard.checkExecutorTriggerAddress(3, current, "http://other:9999"));
    }

    private static JobScopeHeader scopeHeader(boolean canUseExternalTriggerAddress) {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        return new JobScopeHeader(resource, resource, resource, canUseExternalTriggerAddress);
    }
}
