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
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeVO;
import cn.zclabs.panova.jobserver.controller.vo.task.JobTaskVO;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Objects;

/**
 * 任务表的读写适配，沿用 XXL-JOB 的分页条件与自增主键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Repository
@RequiredArgsConstructor
public class JobTaskRepositoryImpl implements JobTaskRepository {

    /**
     * 任务表的 SQL 映射
     */
    private final JobTaskMapper jobTaskMapper;

    /**
     * DO 与领域对象映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;

    /**
     * 任务数据对象转页面响应对象
     */
    private final JobReadAssembler jobReadAssembler;

    @Override
    public JobTask findById(int id) {
        return jobPersistenceAssembler.toTask(jobTaskMapper.selectById(id));
    }

    @Override
    public JobTaskVO findVOById(int id) {
        return jobReadAssembler.toJob(jobTaskMapper.selectById(id));
    }

    @Override
    public JobCodeVO findGlueVOById(int id) {
        return jobReadAssembler.toGlue(jobTaskMapper.selectById(id));
    }

    @Override
    public RPage<JobTaskVO> findPage(JobTaskQueryDTO query) {
        IPage<JobTaskDO> page = PageSupport.toPage(query);
        int group = Objects.requireNonNullElse(query.getJobGroup(), 0);
        int status = Objects.requireNonNullElse(query.getTriggerStatus(), TriggerStatus.UNSPECIFIED.getValue());
        return PageSupport.toResult(jobTaskMapper.selectPage(page, group, status, query.getName(),
            query.getExecutorHandler(), query.getAuthor()), jobReadAssembler::toJob);
    }

    @Override
    public int save(JobTask task) {
        JobTaskDO value = jobPersistenceAssembler.toTaskDO(task);
        jobTaskMapper.insert(value);
        task.setId(value.getId());
        return value.getId();
    }

    @Override
    public int updateConfiguration(JobTask task, boolean reschedule) {
        return jobTaskMapper.updateConfiguration(jobPersistenceAssembler.toTaskDO(task), reschedule);
    }

    @Override
    public int updateCode(JobTask task) {
        return jobTaskMapper.updateCode(jobPersistenceAssembler.toTaskDO(task));
    }

    @Override
    public int updateTriggerState(JobTask task, int expectedStatus) {
        return jobTaskMapper.updateTriggerState(jobPersistenceAssembler.toTaskDO(task), expectedStatus);
    }

    @Override
    public int remove(int id, int version) {
        return jobTaskMapper.deleteById(id, version);
    }

    @Override
    public int countByGroup(int groupId) {
        return jobTaskMapper.selectPageCount(groupId, -1, null, null, null);
    }

    @Override
    public int countAll() {
        return jobTaskMapper.selectAllCount();
    }

}
