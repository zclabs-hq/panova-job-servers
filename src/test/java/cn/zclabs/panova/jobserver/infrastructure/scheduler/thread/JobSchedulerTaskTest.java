/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证调度线程包装器临时清空数据范围，并在异常回退后准确恢复外层数据范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class JobSchedulerTaskTest {

    @AfterEach
    void clear() {
        JobDataScopeHolder.clear();
    }

    @Test
    void callerThreadFallbackRestoresScopeAfterTaskFailure() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobScopeHeader outerHeader = new JobScopeHeader(resource, resource, resource, false);
        JobDataScopeHolder.set(outerHeader);

        JobSchedulerTask task = new JobSchedulerTask(() -> {
            assertFalse(JobDataScopeHolder.isScoped());
            throw new IllegalStateException("test failure");
        });

        assertThrows(IllegalStateException.class, task::run);

        assertTrue(JobDataScopeHolder.isScoped());
        assertSame(outerHeader, JobDataScopeHolder.current().header());
    }

    @Test
    void backgroundTaskClearsTemporaryContextAfterRun() {
        new JobSchedulerTask(() -> assertFalse(JobDataScopeHolder.isScoped())).run();
        assertNull(JobDataScopeHolder.current());
    }
}
