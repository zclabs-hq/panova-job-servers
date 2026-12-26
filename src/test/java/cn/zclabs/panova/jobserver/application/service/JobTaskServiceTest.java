/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.application.assembler.JobTaskCommandAssemblerImpl;
import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskSaveDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskTriggerDTO;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.application.guard.JobTaskWriteGuard;
import cn.zclabs.panova.jobserver.application.port.JobDispatchPort;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobScheduleCalculator;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerStatus;
import com.xxl.job.core.openapi.admin.dto.JobAddRequest;
import com.xxl.job.core.openapi.admin.dto.JobUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务管理核心服务、版本冲突与状态转换测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobTaskServiceTest {

    @Test
    void createAndUpdateEntrypointsUseSerializableIsolation() throws Exception {
        assertEquals(Isolation.SERIALIZABLE, JobTaskService.class
            .getMethod("create", JobTaskSaveDTO.class).getAnnotation(Transactional.class).isolation());
        assertEquals(Isolation.SERIALIZABLE, JobTaskService.class
            .getMethod("createByExecutor", int.class, JobTaskSaveDTO.class).getAnnotation(Transactional.class).isolation());
        assertEquals(Isolation.SERIALIZABLE, JobTaskService.class
            .getMethod("update", int.class, JobTaskSaveDTO.class).getAnnotation(Transactional.class).isolation());
        assertEquals(Isolation.SERIALIZABLE, JobTaskService.class
            .getMethod("updateByExecutor", int.class, int.class, JobTaskSaveDTO.class)
            .getAnnotation(Transactional.class).isolation());
    }

    @Test
    void openApiAssemblerLeavesVersionNull() {
        JobTaskCommandAssemblerImpl assembler = new JobTaskCommandAssemblerImpl();
        assertNull(assembler.toSaveDTO(new JobAddRequest()).version());
        assertNull(assembler.toSaveDTO(new JobUpdateRequest(), 3).version());
    }

    @Test
    void newTaskMapsConfigurationAndCodeWithoutRequestIdentityOrVersion() {
        JobTaskSaveDTO input = new JobTaskSaveDTO(42, 3, "cleanup", "operator", null,
            "FIX_RATE", "60", "DO_NOTHING", "FIRST", null, null, "SERIAL_EXECUTION", 0,
            0, "GLUE_SHELL", "task-source", "initial", "8,9", 7);

        JobTask task = new JobTaskCommandAssemblerImpl().toTask(input);

        assertEquals(0, task.getId());
        assertNull(task.getVersion());
        assertEquals(3, task.getJobGroup());
        assertEquals("8,9", task.getChildJobId());
        assertEquals("GLUE_SHELL", task.getGlueType());
        assertEquals("task-source", task.getGlueSource());
        assertEquals("initial", task.getGlueRemark());
    }

    @Test
    void runningTaskScheduleChangeRecomputesNextTimeAndKeepsCode() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobScheduleCalculator calculator = mock(JobScheduleCalculator.class);
        JobTask existing = task(7, 3, "CRON", "0 0 1 * * ?", TriggerStatus.RUNNING.getValue(), 0);
        existing.setGlueType("GLUE_SHELL");
        existing.setGlueSource("preserved-source");
        existing.setGlueRemark("preserved-remark");
        when(access.requireWritableTask(7)).thenReturn(existing);
        when(calculator.next(eq(existing), any(Date.class))).thenReturn(new Date(1_800_000_000_000L));
        when(tasks.updateConfiguration(existing, true)).thenReturn(1);
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), calculator, mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));
        JobTaskSaveDTO input = new JobTaskSaveDTO(null, 4, "cleanup", "operator", null,
            "FIX_RATE", "60", "DO_NOTHING", "FIRST", "handler", "param", "SERIAL_EXECUTION", 0,
            0, "BEAN", "request-code-must-not-overwrite", "remark", null, 0);

        service.update(7, input);

        assertEquals(4, existing.getJobGroup());
        assertEquals(1_800_000_000_000L, existing.getTriggerNextTime());
        assertEquals("GLUE_SHELL", existing.getGlueType());
        assertEquals("preserved-source", existing.getGlueSource());
        assertEquals("preserved-remark", existing.getGlueRemark());
        verify(tasks).updateConfiguration(existing, true);
    }

    @Test
    void updateRejectsMissingNegativeAndStaleVersions() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobTask existing = task(7, 3, "FIX_RATE", "60", TriggerStatus.RUNNING.getValue(), 5);
        when(access.requireWritableTask(7)).thenReturn(existing);
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class), mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));

        BizException missing = assertThrows(BizException.class, () -> service.update(7, saveInput(null)));
        assertEquals(ResultCode.BAD_REQUEST, missing.getResultCode());

        BizException negative = assertThrows(BizException.class, () -> service.update(7, saveInput(-1)));
        assertEquals(ResultCode.BAD_REQUEST, negative.getResultCode());

        BizException stale = assertThrows(BizException.class, () -> service.update(7, saveInput(4)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, stale.getResultCode());

        when(tasks.updateConfiguration(existing, false)).thenReturn(0);
        BizException conflict = assertThrows(BizException.class, () -> service.update(7, saveInput(5)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, conflict.getResultCode());
    }

    @Test
    void executorUpdateUsesLoadedVersionAndMapsZeroRowsToConflict() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobTask existing = task(7, 3, "FIX_RATE", "60", TriggerStatus.RUNNING.getValue(), 2);
        when(access.requireWritableTask(7)).thenReturn(existing);
        when(tasks.updateConfiguration(existing, false)).thenReturn(1).thenReturn(0);
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class), mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));

        service.updateByExecutor(3, 7, saveInput(null));
        assertEquals(2, existing.getVersion());

        BizException conflict = assertThrows(BizException.class, () -> service.updateByExecutor(3, 7, saveInput(null)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, conflict.getResultCode());
    }

    @Test
    void manualTriggerSubmitsOnce() {
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobDispatchPort dispatch = mock(JobDispatchPort.class);
        JobTaskService service = new JobTaskService(mock(JobTaskRepository.class), access,
            mock(JobTaskWriteGuard.class), new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class),
            dispatch, mock(JobCodeService.class), mock(JobExecutionService.class));

        JobTask task = new JobTask();
        task.setId(7);
        when(access.requireWritableTask(7)).thenReturn(task);
        when(dispatch.trigger(7, "once", "http://10.0.0.1:9999")).thenReturn(true);

        service.trigger(7, new JobTaskTriggerDTO("once", "http://10.0.0.1:9999"));

        var order = inOrder(access, dispatch);
        order.verify(access).requireWritableTask(7);
        order.verify(access).checkTriggerAddress(task, "http://10.0.0.1:9999");
        order.verify(dispatch, times(1)).trigger(7, "once", "http://10.0.0.1:9999");
    }

    @Test
    void fullTriggerPoolReportsBusy() {
        JobDispatchPort dispatch = mock(JobDispatchPort.class);
        JobTaskService service = new JobTaskService(mock(JobTaskRepository.class), mock(JobResourceAccessGuard.class),
            mock(JobTaskWriteGuard.class), new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class),
            dispatch, mock(JobCodeService.class), mock(JobExecutionService.class));
        when(dispatch.trigger(7, "once", null)).thenReturn(false);

        BizException busy = assertThrows(BizException.class,
            () -> service.trigger(7, new JobTaskTriggerDTO("once", null)));

        assertEquals("job.management.trigger-busy", busy.getMessageKey());
    }

    @Test
    void executorTriggerChecksAddressWithTheAuthenticatedToken() {
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobDispatchPort dispatch = mock(JobDispatchPort.class);
        JobTaskService service = new JobTaskService(mock(JobTaskRepository.class), access,
            mock(JobTaskWriteGuard.class), new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class),
            dispatch, mock(JobCodeService.class), mock(JobExecutionService.class));
        JobTask task = task(7, 3, "FIX_RATE", "60", TriggerStatus.STOPPED.getValue(), 0);
        when(access.requireWritableTask(7)).thenReturn(task);
        when(dispatch.trigger(7, "", "http://other:9999")).thenReturn(true);

        service.triggerByExecutor(3, "token-hash", 7, new JobTaskTriggerDTO(null, "http://other:9999"));

        var order = inOrder(access, dispatch);
        order.verify(access).checkExecutorTriggerAddress(3, "token-hash", "http://other:9999");
        order.verify(dispatch).trigger(7, "", "http://other:9999");
    }

    @Test
    void detailRejectsRowsExcludedByDataScope() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        when(tasks.findVOById(7)).thenReturn(null);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        JobTaskService service = new JobTaskService(tasks, guard, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class), mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));

        assertThrows(BizException.class, () -> service.get(7));

        verify(tasks, times(1)).findVOById(7);
        verify(tasks, never()).findById(7);
    }

    @Test
    void configurationWithoutScheduleChangeDoesNotRequestRuntimeUpdate() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobTask existing = task(7, 3, "FIX_RATE", "60", TriggerStatus.RUNNING.getValue(), 1);
        when(access.requireWritableTask(7)).thenReturn(existing);
        when(tasks.updateConfiguration(existing, false)).thenReturn(1);
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class), mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));

        service.update(7, saveInput(1));

        verify(tasks).updateConfiguration(existing, false);
    }

    @Test
    void startAndStopAreIdempotentAndUseConditionalSourceStatus() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobScheduleCalculator calculator = mock(JobScheduleCalculator.class);
        JobTask running = task(7, 3, "FIX_RATE", "60", TriggerStatus.RUNNING.getValue(), 2);
        JobTask stopped = task(8, 3, "FIX_RATE", "60", TriggerStatus.STOPPED.getValue(), 2);
        when(access.requireWritableTask(7)).thenReturn(running);
        when(access.requireWritableTask(8)).thenReturn(stopped);
        when(calculator.next(eq(stopped), any(Date.class))).thenReturn(new Date(1_800_000_000_000L));
        when(tasks.updateTriggerState(running, TriggerStatus.RUNNING.getValue())).thenReturn(1);
        when(tasks.updateTriggerState(stopped, TriggerStatus.STOPPED.getValue())).thenReturn(1);
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), calculator, mock(JobDispatchPort.class),
            mock(JobCodeService.class), mock(JobExecutionService.class));

        service.start(7);
        service.stop(8);
        verify(tasks, never()).updateTriggerState(any(), any(Integer.class));

        service.stop(7);
        assertEquals(TriggerStatus.STOPPED.getValue(), running.getTriggerStatus());
        assertEquals(0, running.getTriggerNextTime());
        verify(tasks).updateTriggerState(running, TriggerStatus.RUNNING.getValue());

        service.start(8);
        assertEquals(TriggerStatus.RUNNING.getValue(), stopped.getTriggerStatus());
        verify(tasks).updateTriggerState(stopped, TriggerStatus.STOPPED.getValue());

        stopped.setTriggerStatus(TriggerStatus.STOPPED.getValue());
        when(tasks.updateTriggerState(stopped, TriggerStatus.STOPPED.getValue())).thenReturn(0);
        BizException conflict = assertThrows(BizException.class, () -> service.start(8));
        assertEquals(ResultCode.CONCURRENT_UPDATE, conflict.getResultCode());
    }

    @Test
    void removeChecksVersionAndSkipsCascadeWhenConflictOccurs() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobCodeService codes = mock(JobCodeService.class);
        JobExecutionService executions = mock(JobExecutionService.class);
        JobTask existing = task(7, 3, "FIX_RATE", "60", TriggerStatus.STOPPED.getValue(), 2);
        when(tasks.findById(7)).thenReturn(existing);
        JobTaskService service = new JobTaskService(tasks, mock(JobResourceAccessGuard.class),
            mock(JobTaskWriteGuard.class), new JobTaskCommandAssemblerImpl(), mock(JobScheduleCalculator.class),
            mock(JobDispatchPort.class), codes, executions);

        BizException missing = assertThrows(BizException.class, () -> service.remove(7, new JobVersionDTO(null)));
        assertEquals(ResultCode.BAD_REQUEST, missing.getResultCode());

        BizException stale = assertThrows(BizException.class, () -> service.remove(7, new JobVersionDTO(1)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, stale.getResultCode());
        verify(executions, never()).removeByTaskId(7);
        verify(codes, never()).removeByTaskId(7);

        when(tasks.remove(7, 2)).thenReturn(0);
        BizException race = assertThrows(BizException.class, () -> service.removeByExecutor(3, 7));
        assertEquals(ResultCode.CONCURRENT_UPDATE, race.getResultCode());
        verify(executions, never()).removeByTaskId(7);
        verify(codes, never()).removeByTaskId(7);

        when(tasks.remove(7, 2)).thenReturn(1);
        service.remove(7, new JobVersionDTO(2));
        verify(executions).removeByTaskId(7);
        verify(codes).removeByTaskId(7);
    }

    private static JobTask task(int id, int groupId, String scheduleType, String scheduleConf,
                                int status, int version) {
        JobTask task = new JobTask();
        task.setId(id);
        task.setJobGroup(groupId);
        task.setScheduleType(scheduleType);
        task.setScheduleConf(scheduleConf);
        task.setGlueType("BEAN");
        task.setTriggerStatus(status);
        task.setVersion(version);
        task.setScheduleVersion(0L);
        return task;
    }

    private static JobTaskSaveDTO saveInput(Integer version) {
        return new JobTaskSaveDTO(null, 3, "new name", "operator", null,
            "FIX_RATE", "60", "DO_NOTHING", "FIRST", "handler", null, "SERIAL_EXECUTION", 0,
            0, "BEAN", null, null, null, version);
    }
}
