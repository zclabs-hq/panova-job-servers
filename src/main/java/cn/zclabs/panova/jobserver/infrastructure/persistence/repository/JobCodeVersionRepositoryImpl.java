/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.repository;

import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.application.assembler.JobReadAssembler;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeHistoryVO;
import cn.zclabs.panova.jobserver.domain.entity.JobCodeVersion;
import cn.zclabs.panova.jobserver.domain.repository.JobCodeVersionRepository;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobCodeVersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * GLUE 历史仓储，保留原生最近版本清理策略
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Repository
@RequiredArgsConstructor
public class JobCodeVersionRepositoryImpl implements JobCodeVersionRepository {

    /**
     * 历史版本 SQL
     */
    private final JobCodeVersionMapper jobCodeVersionMapper;
    /**
     * 写模型映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;
    /**
     * 表对象到页面读模型的映射
     */
    private final JobReadAssembler jobReadAssembler;

    @Override
    public List<JobCodeHistoryVO> findVOByJobId(int jobId) {
        return jobCodeVersionMapper.selectByJobId(jobId).stream().map(jobReadAssembler::toGlueHistory).toList();
    }

    @Override
    public boolean save(JobCodeVersion version) {
        return jobCodeVersionMapper.insert(jobPersistenceAssembler.toCodeVersionDO(version)) > 0;
    }

    @Override
    public int removeOld(int jobId, int keep) {
        return jobCodeVersionMapper.deleteOld(jobId, keep);
    }

    @Override
    public int removeByJobId(int jobId) {
        return jobCodeVersionMapper.deleteByJobId(jobId);
    }
}
