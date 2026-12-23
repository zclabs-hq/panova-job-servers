/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.JobTriggerManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 验证触发池拒绝时返回 false、失败重试派发前确认原执行未成功、停止时处理完已入队的触发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class JobTriggerPoolManagerTest {

    /** 原生触发器 */
    private final JobTriggerManager trigger = mock(JobTriggerManager.class);
    /** 执行记录 Mapper */
    private final JobExecutionMapper executions = mock(JobExecutionMapper.class);
    /** 被测触发池 */
    private final JobTriggerPoolManager pools = new JobTriggerPoolManager();

    @BeforeEach
    void setUp() {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        when(lifecycle.getTriggerPoolFastMax()).thenReturn(200);
        when(lifecycle.getTriggerPoolSlowMax()).thenReturn(100);
        when(lifecycle.getJobTrigger()).thenReturn(trigger);
        when(lifecycle.getJobExecutionMapper()).thenReturn(executions);
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", lifecycle);
        pools.start();
    }

    @AfterEach
    void tearDown() {
        ((ThreadPoolExecutor) ReflectionTestUtils.getField(pools, "fastTriggerPool")).shutdownNow();
        ((ThreadPoolExecutor) ReflectionTestUtils.getField(pools, "slowTriggerPool")).shutdownNow();
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", null);
    }

    @Test
    void rejectedSubmissionReturnsFalseInsteadOfReportingAccepted() {
        ((ThreadPoolExecutor) ReflectionTestUtils.getField(pools, "fastTriggerPool")).shutdown();

        assertThat(pools.trigger(7, TriggerTypeEnum.MANUAL, -1, null, "", null)).isFalse();
        verify(trigger, never()).trigger(anyInt(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void retryIsSkippedWhenTheOriginalExecutionSucceededBeforeDispatch() {
        JobExecutionDO original = new JobExecutionDO();
        original.setId(11L);
        original.setHandleCode(200);
        when(executions.selectById(11L)).thenReturn(original);

        assertThat(pools.retry(11L, 7, 1, null, null)).isTrue();
        pools.stop();

        verify(executions).selectById(11L);
        verify(trigger, never()).trigger(anyInt(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void retryIsDispatchedWhileTheOriginalExecutionIsStillUnsuccessful() {
        JobExecutionDO original = new JobExecutionDO();
        original.setId(11L);
        original.setHandleCode(0);
        when(executions.selectById(11L)).thenReturn(original);

        assertThat(pools.retry(11L, 7, 1, "0/2", "param")).isTrue();

        verify(trigger, timeout(5000)).trigger(7, TriggerTypeEnum.RETRY, 1, "0/2", "param", null);
    }

    @Test
    void stopLetsQueuedTriggersFinishInsteadOfInterruptingThem() {
        AtomicBoolean interrupted = new AtomicBoolean();
        doAnswer(call -> {
            try {
                TimeUnit.MILLISECONDS.sleep(300);
            } catch (InterruptedException ex) {
                interrupted.set(true);
                Thread.currentThread().interrupt();
            }
            return null;
        }).when(trigger).trigger(7, TriggerTypeEnum.MANUAL, -1, null, "", null);

        assertThat(pools.trigger(7, TriggerTypeEnum.MANUAL, -1, null, "", null)).isTrue();
        pools.stop();

        verify(trigger).trigger(7, TriggerTypeEnum.MANUAL, -1, null, "", null);
        assertThat(interrupted).isFalse();
    }
}
