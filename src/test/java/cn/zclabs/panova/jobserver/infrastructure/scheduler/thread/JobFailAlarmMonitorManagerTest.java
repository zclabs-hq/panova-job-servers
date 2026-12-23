/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm.JobAlarmer;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 失败巡检单条记录的状态回写：触发池拒绝或处理异常时解除锁定，原执行已成功时不再重试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-26
 */
class JobFailAlarmMonitorManagerTest {

    /** 失败记录 ID */
    private static final long LOG_ID = 11L;

    /** 执行记录 Mapper */
    private final JobExecutionMapper executions = mock(JobExecutionMapper.class);
    /** 任务 Mapper */
    private final JobTaskMapper tasks = mock(JobTaskMapper.class);
    /** 触发池 */
    private final JobTriggerPoolManager pools = mock(JobTriggerPoolManager.class);
    /** 告警发送 */
    private final JobAlarmer alarmer = mock(JobAlarmer.class);
    /** 失败记录 */
    private final JobExecutionDO failed = new JobExecutionDO();

    @BeforeEach
    void setUp() {
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        when(lifecycle.getJobExecutionMapper()).thenReturn(executions);
        when(lifecycle.getJobTaskMapper()).thenReturn(tasks);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(pools);
        when(lifecycle.getJobAlarmer()).thenReturn(alarmer);
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", lifecycle);

        failed.setId(LOG_ID);
        failed.setJobId(7);
        failed.setTriggerCode(500);
        failed.setHandleCode(0);
        failed.setExecutorFailRetryCount(2);
        failed.setTriggerMsg("trigger-failed");
        JobTaskDO task = new JobTaskDO();
        task.setId(7);
        when(executions.selectFailJobLogIds(1000)).thenReturn(List.of(LOG_ID));
        when(executions.updateAlarmStatus(LOG_ID, 0, -1)).thenReturn(1);
        when(executions.selectById(LOG_ID)).thenReturn(failed);
        when(tasks.selectById(7)).thenReturn(task);
    }

    @AfterEach
    void tearDown() {
        ReflectionTestUtils.setField(JobSchedulerLifecycle.class, "adminConfig", null);
    }

    @Test
    void submittedRetryAppendsTheRetryNoteAndRecordsTheAlarmResult() {
        when(pools.retry(LOG_ID, 7, 1, null, null)).thenReturn(true);
        when(alarmer.alarm(any(), any())).thenReturn(true);

        new JobFailAlarmMonitorManager().monitorFailLogs();

        verify(executions).updateTriggerInfo(failed);
        verify(executions).updateAlarmStatus(LOG_ID, -1, 2);
    }

    @Test
    void rejectedRetryReleasesTheRecordForTheNextRoundWithoutAlarm() {
        when(pools.retry(LOG_ID, 7, 1, null, null)).thenReturn(false);

        new JobFailAlarmMonitorManager().monitorFailLogs();

        verify(executions).updateAlarmStatus(LOG_ID, -1, 0);
        verify(executions, never()).updateTriggerInfo(any());
        verify(alarmer, never()).alarm(any(), any());
    }

    @Test
    void failureBeforeRetrySubmissionReleasesTheRecord() {
        when(tasks.selectById(7)).thenThrow(new IllegalStateException("database unavailable"));

        new JobFailAlarmMonitorManager().monitorFailLogs();

        verify(pools, never()).retry(anyLong(), anyInt(), anyInt(), any(), any());
        verify(executions).updateAlarmStatus(LOG_ID, -1, 0);
    }

    @Test
    void failureAfterRetrySubmissionMarksAlarmFailedSoTheRetryIsNotRepeated() {
        when(pools.retry(LOG_ID, 7, 1, null, null)).thenReturn(true);
        when(alarmer.alarm(any(), any())).thenThrow(new IllegalStateException("mail unavailable"));

        new JobFailAlarmMonitorManager().monitorFailLogs();

        verify(executions).updateAlarmStatus(LOG_ID, -1, 3);
        verify(executions, never()).updateAlarmStatus(LOG_ID, -1, 0);
    }

    @Test
    void originalSuccessArrivingBeforeLoadSkipsRetryAndAlarm() {
        failed.setHandleCode(200);

        new JobFailAlarmMonitorManager().monitorFailLogs();

        verify(pools, never()).retry(anyLong(), anyInt(), anyInt(), any(), any());
        verify(alarmer, never()).alarm(any(), any());
        verify(executions, never()).updateAlarmStatus(LOG_ID, -1, 0);
    }
}
