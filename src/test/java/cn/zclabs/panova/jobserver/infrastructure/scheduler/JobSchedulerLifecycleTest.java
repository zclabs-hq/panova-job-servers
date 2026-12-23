/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobDailyReportMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobLockMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobRegistryMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm.JobAlarmer;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.complete.JobCompleter;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobCompletionManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobFailAlarmMonitorManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobLogReportManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobRegistryManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobScheduleManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobTriggerPoolManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.JobTriggerManager;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;

/**
 * 校验独立调度引擎的启停顺序及默认执行器令牌自动补齐行为
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class JobSchedulerLifecycleTest {

    @Test
    void startsOneOfEachManagerAndStopsThemInExactReverseOrder() {
        JobSchedulerProperties properties = new JobSchedulerProperties(
            "test-access-token", 3, 300, 200, 100, 30);
        JobExecutorMapper executorMapper = mock(JobExecutorMapper.class);
        JobSchedulerLifecycle lifecycle = new JobSchedulerLifecycle(mock(JobAlarmer.class), mock(JobCompleter.class),
            properties, mock(JobDailyReportMapper.class), mock(JobExecutionMapper.class),
            executorMapper, mock(JobLockMapper.class), mock(JobRegistryMapper.class),
            mock(JobTaskMapper.class), mock(JobTriggerManager.class), mock(PlatformTransactionManager.class));

        try (var triggerPools = mockConstruction(JobTriggerPoolManager.class);
             var registries = mockConstruction(JobRegistryManager.class);
             var alarms = mockConstruction(JobFailAlarmMonitorManager.class);
             var completions = mockConstruction(JobCompletionManager.class);
             var reports = mockConstruction(JobLogReportManager.class);
             var schedules = mockConstruction(JobScheduleManager.class)) {
            lifecycle.afterPropertiesSet();
            assertSame(lifecycle, JobSchedulerLifecycle.getInstance());
            verify(executorMapper).updateBlankAccessToken("test-access-token");
            assertEquals(1, triggerPools.constructed().size());
            assertEquals(1, registries.constructed().size());
            assertEquals(1, alarms.constructed().size());
            assertEquals(1, completions.constructed().size());
            assertEquals(1, reports.constructed().size());
            assertEquals(1, schedules.constructed().size());

            JobTriggerPoolManager triggerPool = triggerPools.constructed().getFirst();
            JobRegistryManager registry = registries.constructed().getFirst();
            JobFailAlarmMonitorManager alarm = alarms.constructed().getFirst();
            JobCompletionManager completion = completions.constructed().getFirst();
            JobLogReportManager report = reports.constructed().getFirst();
            JobScheduleManager schedule = schedules.constructed().getFirst();
            InOrder order = inOrder(triggerPool, registry, alarm, completion, report, schedule);
            order.verify(triggerPool).start();
            order.verify(registry).start();
            order.verify(alarm).start();
            order.verify(completion).start();
            order.verify(report).start();
            order.verify(schedule).start();

            lifecycle.destroy();
            order.verify(schedule).stop();
            order.verify(report).stop();
            order.verify(completion).stop();
            order.verify(alarm).stop();
            order.verify(registry).stop();
            order.verify(triggerPool).stop();
        } finally {
            ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", null);
        }
    }
}
