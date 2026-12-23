/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.infrastructure.mybatis.PageSupport;
import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.application.assembler.JobReadAssembler;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogGroupVO;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 执行器分组仓储，查询结果转换为页面模型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Repository
@RequiredArgsConstructor
public class JobExecutorRepositoryImpl implements JobExecutorRepository {

    /**
     * 分组 SQL
     */
    private final JobExecutorMapper jobExecutorMapper;
    /**
     * 写模型映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;
    /**
     * 表对象到页面读模型的映射
     */
    private final JobReadAssembler jobReadAssembler;

    @Override
    public JobExecutor findById(int id) {
        return jobPersistenceAssembler.toExecutor(jobExecutorMapper.selectById(id));
    }

    @Override
    public JobExecutorVO findVOById(int id) {
        return jobReadAssembler.toGroup(jobExecutorMapper.selectById(id));
    }

    @Override
    public List<JobExecutorVO> findAllVO(List<Integer> groupIds) {
        return jobExecutorMapper.selectByIds(groupIds).stream().map(jobReadAssembler::toGroup).toList();
    }

    @Override
    public List<JobLogGroupVO> findLogScopeGroups(List<Integer> groupIds) {
        return jobExecutorMapper.selectByIds(groupIds).stream()
            .map(jobReadAssembler::toLogGroup).toList();
    }

    @Override
    public RPage<JobExecutorVO> findPage(JobExecutorQueryDTO query) {
        IPage<JobExecutorDO> page = PageSupport.toPage(query);
        return PageSupport.toResult(jobExecutorMapper.selectPage(page, query.getAppName(), query.getName()),
            jobReadAssembler::toGroup);
    }

    @Override
    public JobExecutor findByAppName(String appName) {
        return jobPersistenceAssembler.toExecutor(jobExecutorMapper.selectByAppName(appName));
    }

    @Override
    public boolean save(JobExecutor group) {
        JobExecutorDO value = jobPersistenceAssembler.toExecutorDO(group);
        boolean saved = jobExecutorMapper.insert(value) > 0;
        group.setId(value.getId());
        return saved;
    }

    @Override
    public int update(JobExecutor group) {
        return jobExecutorMapper.update(jobPersistenceAssembler.toExecutorDO(group));
    }

    @Override
    public int remove(int id, int version) {
        return jobExecutorMapper.deleteById(id, version);
    }

    @Override
    public int countAll() {
        return jobExecutorMapper.selectPageCount(null, null);
    }
}
