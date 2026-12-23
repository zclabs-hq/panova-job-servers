/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobTriggerPoolManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 验证过期处理策略返回补发是否进入了触发池，调度扫描据此决定是否放回时间环
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class MisfireHandlerTest {

    /** 触发池 */
    private final JobTriggerPoolManager pools = mock(JobTriggerPoolManager.class);

    @BeforeEach
    void setUp() {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(pools);
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", lifecycle);
    }

    @AfterEach
    void tearDown() {
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", null);
    }

    @Test
    void fireOnceNowReportsWhetherTheCompensationEnteredThePool() {
        MisfireHandler handler = MisfireStrategyEnum.FIRE_ONCE_NOW.getMisfireHandler();
        when(pools.trigger(7, TriggerTypeEnum.MISFIRE, -1, null, null, null)).thenReturn(false);
        assertThat(handler.handle(7)).isFalse();

        when(pools.trigger(7, TriggerTypeEnum.MISFIRE, -1, null, null, null)).thenReturn(true);
        assertThat(handler.handle(7)).isTrue();
    }

    @Test
    void doNothingIsAlwaysHandledWithoutTriggering() {
        assertThat(MisfireStrategyEnum.DO_NOTHING.getMisfireHandler().handle(7)).isTrue();
        verifyNoInteractions(pools);
    }
}
