/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.repository;

import cn.zclabs.panova.jobserver.domain.repository.JobRegistryRepository;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobRegistryDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobRegistryMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import com.xxl.job.core.constant.Const;
import com.xxl.job.core.constant.RegistTypeEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 从官方心跳注册表筛选在线执行器地址
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Repository
@RequiredArgsConstructor
public class JobRegistryRepositoryImpl implements JobRegistryRepository {

    /**
     * 执行器注册 SQL
     */
    private final JobRegistryMapper jobRegistryMapper;

    @Override
    public List<String> findOnlineAddresses(String appName) {
        return jobRegistryMapper.selectAll(Const.DEAD_TIMEOUT, JobDateUtils.now()).stream()
            .filter(item -> RegistTypeEnum.EXECUTOR.name().equals(item.getRegistryGroup()))
            .filter(item -> appName.equals(item.getRegistryKey()))
            .map(JobRegistryDO::getRegistryValue).distinct().sorted().toList();
    }

    @Override
    public int removeByAppName(String appName) {
        return jobRegistryMapper.deleteByRegistryGroupAndKey(RegistTypeEnum.EXECUTOR.name(), appName);
    }
}
