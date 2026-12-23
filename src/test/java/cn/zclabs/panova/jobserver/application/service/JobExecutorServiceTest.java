/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.application.assembler.JobExecutorCommandAssemblerImpl;
import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorSaveDTO;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobRegistryRepository;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 执行器分组维护、版本冲突与删除约束测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class JobExecutorServiceTest {

    @BeforeEach
    void setupScope() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobDataScopeHolder.set(new JobScopeHeader(resource, resource, resource, true));
    }

    @AfterEach
    void clearScope() {
        JobDataScopeHolder.clear();
    }

    @Test
    void automaticAddressesRefreshFromRegistryWithVersionZero() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobRegistryRepository registry = mock(JobRegistryRepository.class);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        when(guard.requireWritableGroup(7)).thenReturn(existing(0));
        when(executors.update(any(JobExecutor.class))).thenReturn(1);
        when(registry.findOnlineAddresses("example-job")).thenReturn(List.of("http://a", "http://b"));
        JobExecutorService service = new JobExecutorService(executors, registry, guard,
            new JobExecutorCommandAssemblerImpl());

        service.update(7, new JobExecutorSaveDTO(null, "example-job", "Example", 0, "stale",
            "0123456789abcdef0123456789abcdef", 0));

        ArgumentCaptor<JobExecutor> saved = ArgumentCaptor.forClass(JobExecutor.class);
        verify(executors).update(saved.capture());
        assertEquals(0, saved.getValue().getAddressType());
        assertEquals(0, saved.getValue().getVersion());
        assertEquals("http://a,http://b", saved.getValue().getAddressList());
    }

    @Test
    void nonzeroManualAddressTypeRetainsRawNativeValue() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobRegistryRepository registry = mock(JobRegistryRepository.class);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        when(guard.requireWritableGroup(7)).thenReturn(existing(2));
        when(executors.update(any(JobExecutor.class))).thenReturn(1);
        JobExecutorService service = new JobExecutorService(executors, registry, guard,
            new JobExecutorCommandAssemblerImpl());

        service.update(7, new JobExecutorSaveDTO(null, "example-job", "Example", 2,
            "http://127.0.0.1:9999", "0123456789abcdef0123456789abcdef", 2));

        ArgumentCaptor<JobExecutor> saved = ArgumentCaptor.forClass(JobExecutor.class);
        verify(executors).update(saved.capture());
        assertEquals(2, saved.getValue().getAddressType());
        assertEquals(2, saved.getValue().getVersion());
        assertEquals("http://127.0.0.1:9999", saved.getValue().getAddressList());
        verify(registry, never()).findOnlineAddresses("example-job");
    }

    @Test
    void updateKeepsStoredAppNameAndSavesAccessToken() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        when(guard.requireWritableGroup(7)).thenReturn(existing(1));
        when(executors.update(any(JobExecutor.class))).thenReturn(1);
        JobExecutorService service = new JobExecutorService(executors, mock(JobRegistryRepository.class), guard,
            new JobExecutorCommandAssemblerImpl());

        service.update(7, new JobExecutorSaveDTO(null, "renamed-job", "Example", 1,
            "http://127.0.0.1:9999", "fedcba9876543210fedcba9876543210", 1));

        ArgumentCaptor<JobExecutor> saved = ArgumentCaptor.forClass(JobExecutor.class);
        verify(executors).update(saved.capture());
        assertEquals("example-job", saved.getValue().getAppName());
        assertEquals("fedcba9876543210fedcba9876543210", saved.getValue().getAccessToken());
    }

    @Test
    void updateRejectsMissingNegativeAndStaleVersions() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobResourceAccessGuard guard = mock(JobResourceAccessGuard.class);
        when(guard.requireWritableGroup(7)).thenReturn(existing(3));
        JobExecutorService service = new JobExecutorService(executors, mock(JobRegistryRepository.class), guard,
            new JobExecutorCommandAssemblerImpl());

        BizException missing = assertThrows(BizException.class, () -> service.update(7,
            new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, "0123456789abcdef0123456789abcdef", null)));
        assertEquals(ResultCode.BAD_REQUEST, missing.getResultCode());

        BizException negative = assertThrows(BizException.class, () -> service.update(7,
            new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, "0123456789abcdef0123456789abcdef", -1)));
        assertEquals(ResultCode.BAD_REQUEST, negative.getResultCode());

        BizException stale = assertThrows(BizException.class, () -> service.update(7,
            new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, "0123456789abcdef0123456789abcdef", 2)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, stale.getResultCode());

        when(executors.update(any(JobExecutor.class))).thenReturn(0);
        BizException race = assertThrows(BizException.class, () -> service.update(7,
            new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, "0123456789abcdef0123456789abcdef", 3)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, race.getResultCode());
    }

    @Test
    void detailReturnsViewOrThrowsNotFound() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutorVO vo = new JobExecutorVO(7, "example-job", "Example", 0, null, true, null, List.of(), 4);
        when(executors.findVOById(7)).thenReturn(vo);
        when(executors.findVOById(8)).thenReturn(null);
        JobExecutorService service = new JobExecutorService(executors, mock(JobRegistryRepository.class),
            mock(JobResourceAccessGuard.class), new JobExecutorCommandAssemblerImpl());

        assertEquals(4, service.get(7).version());
        BizException missing = assertThrows(BizException.class, () -> service.get(8));
        assertEquals(ResultCode.NOT_FOUND, missing.getResultCode());
    }

    @Test
    void createReturnsGeneratedGroupIdAndMapsDuplicateKeyException() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        when(executors.save(any(JobExecutor.class))).thenAnswer(invocation -> {
            JobExecutor arg = invocation.getArgument(0);
            arg.setId(42);
            return true;
        });
        JobExecutorService service = new JobExecutorService(executors, mock(JobRegistryRepository.class),
            mock(JobResourceAccessGuard.class), new JobExecutorCommandAssemblerImpl());

        int id = service.create(
            new JobExecutorSaveDTO(null, "new-job", "New Job", 0, null, "0123456789abcdef0123456789abcdef", null));
        assertEquals(42, id);

        when(executors.findByAppName("example-job")).thenReturn(existing(0));
        BizException error = assertThrows(BizException.class, () -> service.create(
            new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, "0123456789abcdef0123456789abcdef", null)));
        assertEquals("job.management.group-appname-duplicate", error.getMessageKey());

        when(executors.findByAppName("race-job")).thenReturn(null);
        when(executors.save(any(JobExecutor.class))).thenThrow(new DuplicateKeyException("duplicate app_name"));
        BizException race = assertThrows(BizException.class, () -> service.create(
            new JobExecutorSaveDTO(null, "race-job", "Race", 0, null, "0123456789abcdef0123456789abcdef", null)));
        assertEquals("job.management.group-appname-duplicate", race.getMessageKey());
    }

    @Test
    void accessTokenRejectsShortOrWhitespaceValues() {
        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobExecutorService service = new JobExecutorService(executors, mock(JobRegistryRepository.class),
            mock(JobResourceAccessGuard.class), new JobExecutorCommandAssemblerImpl());

        for (String token : List.of("abc", "group token", "", "short-11-chars")) {
            BizException error = assertThrows(BizException.class, () -> service.create(
                new JobExecutorSaveDTO(null, "example-job", "Example", 0, null, token, null)));
            assertEquals("job.management.group-token-invalid", error.getMessageKey());
        }
        verify(executors, never()).save(any(JobExecutor.class));
    }

    @Test
    void deletionUsesSerializableTransactionChecksVersionAndCleansRegistryOnlyOnSuccess() throws Exception {
        Transactional transactional = JobExecutorService.class
            .getMethod("remove", int.class, JobVersionDTO.class)
            .getAnnotation(Transactional.class);
        assertEquals(Isolation.SERIALIZABLE, transactional.isolation());

        JobExecutorRepository executors = mock(JobExecutorRepository.class);
        JobRegistryRepository registry = mock(JobRegistryRepository.class);
        JobResourceAccessGuard resources = mock(JobResourceAccessGuard.class);
        when(executors.findById(7)).thenReturn(existing(2));
        when(executors.remove(7, 2)).thenReturn(1);
        JobExecutorService service = new JobExecutorService(executors, registry, resources,
            new JobExecutorCommandAssemblerImpl());

        BizException missing = assertThrows(BizException.class, () -> service.remove(7, new JobVersionDTO(null)));
        assertEquals(ResultCode.BAD_REQUEST, missing.getResultCode());

        BizException stale = assertThrows(BizException.class, () -> service.remove(7, new JobVersionDTO(1)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, stale.getResultCode());
        verify(registry, never()).removeByAppName(any());

        service.remove(7, new JobVersionDTO(2));

        var order = inOrder(executors, resources, registry);
        order.verify(resources).assertGroupDeletionAllowed(7);
        order.verify(executors).remove(7, 2);
        order.verify(registry).removeByAppName("example-job");

        when(executors.remove(7, 2)).thenReturn(0);
        BizException conflict = assertThrows(BizException.class, () -> service.remove(7, new JobVersionDTO(2)));
        assertEquals(ResultCode.CONCURRENT_UPDATE, conflict.getResultCode());
        verify(registry).removeByAppName("example-job");
    }

    private static JobExecutor existing(int version) {
        JobExecutor group = new JobExecutor();
        group.setId(7);
        group.setAppName("example-job");
        group.setName("Example");
        group.setAccessToken("0123456789abcdef0123456789abcdef");
        group.setVersion(version);
        return group;
    }
}
