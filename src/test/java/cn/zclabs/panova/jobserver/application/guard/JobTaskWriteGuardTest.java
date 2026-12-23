/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.guard;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobScheduleCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 校验任务写守卫的通用字段、子任务引用及 SHELL 回车换行规范化规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobTaskWriteGuardTest {

    @Test
    void updateChecksTargetGroupAndChildTasksActualOwnership() {
        JobResourceAccessGuard resources = mock(JobResourceAccessGuard.class);
        JobScheduleCalculator calculator = mock(JobScheduleCalculator.class);
        JobTaskWriteGuard policy = new JobTaskWriteGuard(resources, calculator);
        JobTask task = new JobTask();
        task.setId(7);
        task.setJobGroup(4);
        task.setName("cleanup");
        task.setAuthor("operator");
        task.setScheduleType("NONE");
        task.setMisfireStrategy("DO_NOTHING");
        task.setExecutorRouteStrategy("FIRST");
        task.setExecutorBlockStrategy("SERIAL_EXECUTION");
        task.setChildJobId("8");
        task.setExecutorHandler("  handler  ");

        policy.validateUpdate(task);

        verify(resources).requireGroup(4);
        verify(resources).requireWritableTask(8);
        assertEquals("handler", task.getExecutorHandler());
        assertEquals("8", task.getChildJobId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void beanUpdateRequiresHandler(String handler) {
        JobTaskWriteGuard policy = new JobTaskWriteGuard(mock(JobResourceAccessGuard.class),
            mock(JobScheduleCalculator.class));
        JobTask task = new JobTask();
        task.setId(7);
        task.setJobGroup(3);
        task.setName("cleanup");
        task.setAuthor("operator");
        task.setScheduleType("NONE");
        task.setMisfireStrategy("DO_NOTHING");
        task.setExecutorRouteStrategy("FIRST");
        task.setExecutorBlockStrategy("SERIAL_EXECUTION");
        task.setGlueType("BEAN");
        task.setExecutorHandler(handler);

        assertThrows(BizException.class, () -> policy.validateUpdate(task));
    }

    @Test
    void shellCreateStripsCarriageReturnsAndBeanRequiresHandler() {
        JobTaskWriteGuard policy = new JobTaskWriteGuard(mock(JobResourceAccessGuard.class),
            mock(JobScheduleCalculator.class));

        JobTask shell = new JobTask();
        shell.setJobGroup(3);
        shell.setName("cleanup");
        shell.setAuthor("operator");
        shell.setScheduleType("NONE");
        shell.setMisfireStrategy("DO_NOTHING");
        shell.setExecutorRouteStrategy("FIRST");
        shell.setExecutorBlockStrategy("SERIAL_EXECUTION");
        shell.setGlueType("GLUE_SHELL");
        shell.setGlueSource("echo a\r\necho b\r\n");

        policy.validateCreate(shell);
        assertEquals("echo a\necho b\n", shell.getGlueSource());

        JobTask bean = new JobTask();
        bean.setJobGroup(3);
        bean.setName("cleanup");
        bean.setAuthor("operator");
        bean.setScheduleType("NONE");
        bean.setMisfireStrategy("DO_NOTHING");
        bean.setExecutorRouteStrategy("FIRST");
        bean.setExecutorBlockStrategy("SERIAL_EXECUTION");
        bean.setGlueType("BEAN");

        assertThrows(BizException.class, () -> policy.validateCreate(bean));
    }
}
