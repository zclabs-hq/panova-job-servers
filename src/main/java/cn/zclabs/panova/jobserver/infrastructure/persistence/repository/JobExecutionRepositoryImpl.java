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
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.mybatis.PageSupport;
import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.application.assembler.JobReadAssembler;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobExecutionVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutionStatus;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 执行记录仓储，沿用 XXL-JOB 的查询条件及单批清理上限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Repository
@RequiredArgsConstructor
public class JobExecutionRepositoryImpl implements JobExecutionRepository {

    /**
     * 执行记录每批最多清理一千条
     */
    private static final int CLEAR_BATCH_SIZE = 1000;

    /**
     * 执行记录 SQL
     */
    private final JobExecutionMapper jobExecutionMapper;
    /**
     * 执行记录领域实体与数据对象的映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;
    /**
     * 执行记录数据对象转页面响应对象
     */
    private final JobReadAssembler jobReadAssembler;

    @Override
    public List<Integer> findHistoricalGroupIds(List<Integer> groupIds) {
        return jobExecutionMapper.selectHistoricalGroupIds(groupIds);
    }

    @Override
    public JobExecution findById(long id) {
        return jobPersistenceAssembler.toExecution(jobExecutionMapper.selectById(id));
    }

    @Override
    public JobExecutionVO findVOById(long id) {
        return jobReadAssembler.toLog(jobExecutionMapper.selectById(id));
    }

    @Override
    public RPage<JobExecutionVO> findPage(JobExecutionQueryDTO query) {
        IPage<JobExecutionDO> page = PageSupport.toPage(query);
        int group = Objects.requireNonNullElse(query.getJobGroup(), 0);
        int jobId = Objects.requireNonNullElse(query.getJobId(), 0);
        JobExecutionStatus status = JobExecutionStatus.fromNativeValue(query.getLogStatus());
        Date[] range = parseRange(query.getFilterTime());
        return PageSupport.toResult(jobExecutionMapper.selectPage(page, group, jobId, range[0], range[1], status),
            jobReadAssembler::toLog);
    }

    @Override
    public boolean update(JobExecution execution) {
        return jobExecutionMapper.updateHandleInfo(jobPersistenceAssembler.toExecutionDO(execution)) > 0;
    }

    @Override
    public int removeByJobId(int jobId) {
        return jobExecutionMapper.deleteByJobId(jobId);
    }

    @Override
    public List<Long> findClearIds(int groupId, int jobId, Date before, int keepCount) {
        return jobExecutionMapper.selectClearLogIds(groupId, jobId, before, keepCount, CLEAR_BATCH_SIZE);
    }

    @Override
    public int removeAll(List<Long> ids) {
        return ids.isEmpty() ? 0 : jobExecutionMapper.deleteByIds(ids);
    }

    /**
     * 将原页面的“开始 - 结束”筛选转换为固定调度时区的日期
     *
     * @param filterTime 页面时间范围
     * @return {@code Date[]} 两端边界；未筛选时两端均为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static Date[] parseRange(String filterTime) {
        if (StringUtils.isBlank(filterTime)) {
            return new Date[]{null, null};
        }
        String[] values = filterTime.split(" - ", -1);
        if (values.length != 2) {
            throw BizException.i18n("job.management.log-range-invalid");
        }
        try {
            Date from = JobDateUtils.parseDateTime(values[0]);
            Date to = JobDateUtils.parseDateTime(values[1]);
            if (from.after(to)) {
                throw BizException.i18n("job.management.log-range-invalid");
            }
            return new Date[]{from, to};
        } catch (IllegalArgumentException ex) {
            throw BizException.i18n("job.management.log-range-invalid");
        }
    }

}
