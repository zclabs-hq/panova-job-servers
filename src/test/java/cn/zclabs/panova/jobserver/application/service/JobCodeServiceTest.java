/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.application.dto.code.JobCodeSaveDTO;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobCodeVersion;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobCodeVersionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务代码保存、版本冲突与数据范围测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobCodeServiceTest {

    @Test
    void saveUpdatesTaskAndVersionInSingleTransactionWithVersionZero() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobCodeVersionRepository versions = mock(JobCodeVersionRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobTask task = glueTask(0);
        when(access.requireWritableTask(7)).thenReturn(task);
        when(tasks.updateCode(task)).thenReturn(1);
        when(versions.save(any(JobCodeVersion.class))).thenReturn(true);
        JobCodeService service = new JobCodeService(versions, tasks, access);

        service.save(7, new JobCodeSaveDTO("private-shell-code", "updated source", 0));

        ArgumentCaptor<JobCodeVersion> saved = ArgumentCaptor.forClass(JobCodeVersion.class);
        verify(tasks).updateCode(task);
        verify(versions).save(saved.capture());
        assertEquals("private-shell-code", task.getGlueSource());
        assertEquals(0, task.getVersion());
        assertEquals("private-shell-code", saved.getValue().getGlueSource());
        assertEquals("GLUE_SHELL", saved.getValue().getGlueType());
        assertNotNull(saved.getValue().getAddTime());
        verify(versions).removeOld(7, 30);
    }

    @Test
    void saveRejectsMissingNegativeStaleAndConflictWithoutWritingHistory() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        JobCodeVersionRepository versions = mock(JobCodeVersionRepository.class);
        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        JobTask task = glueTask(2);
        when(access.requireWritableTask(7)).thenReturn(task);
        JobCodeService service = new JobCodeService(versions, tasks, access);

        BizException missing = assertThrows(BizException.class,
            () -> service.save(7, new JobCodeSaveDTO("shell", "updated source", null)));
        assertEquals(ResultCode.BAD_REQUEST, missing.getResultCode());

        BizException negative = assertThrows(BizException.class,
            () -> service.save(7, new JobCodeSaveDTO("shell", "updated source", -1)));
        assertEquals(ResultCode.BAD_REQUEST, negative.getResultCode());

        BizException stale = assertThrows(BizException.class,
            () -> service.save(7, new JobCodeSaveDTO("shell", "updated source", 1)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, stale.getResultCode());
        verify(versions, never()).save(any());
        verify(versions, never()).removeOld(any(Integer.class), any(Integer.class));

        when(tasks.updateCode(task)).thenReturn(0);
        BizException conflict = assertThrows(BizException.class,
            () -> service.save(7, new JobCodeSaveDTO("shell", "updated source", 2)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, conflict.getResultCode());
        verify(versions, never()).save(any());
        verify(versions, never()).removeOld(any(Integer.class), any(Integer.class));
    }

    @Test
    void codeDetailRejectsRowsExcludedByDataScope() {
        JobTaskRepository tasks = mock(JobTaskRepository.class);
        when(tasks.findGlueVOById(7)).thenReturn(null);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        JobCodeService service = new JobCodeService(mock(JobCodeVersionRepository.class), tasks, guard);

        assertThrows(BizException.class, () -> service.get(7));

        verify(tasks, times(1)).findGlueVOById(7);
        verify(tasks, never()).findById(7);
    }

    private static JobTask glueTask(int version) {
        JobTask task = new JobTask();
        task.setId(7);
        task.setJobGroup(3);
        task.setGlueType("GLUE_SHELL");
        task.setVersion(version);
        return task;
    }
}
