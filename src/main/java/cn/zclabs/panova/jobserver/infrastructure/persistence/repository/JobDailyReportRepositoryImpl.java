/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.repository;

import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.model.JobDailyReport;
import cn.zclabs.panova.jobserver.domain.repository.JobDailyReportRepository;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobDailyReportDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobDailyReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

/**
 * 将调度日报的查询结果转换为总体统计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-26
 */
@Repository
@RequiredArgsConstructor
public class JobDailyReportRepositoryImpl implements JobDailyReportRepository {

    /**
     * 日报 SQL
     */
    private final JobDailyReportMapper jobDailyReportMapper;
    /**
     * 调度表数据对象转换器
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;

    @Override
    public JobDailyReport findTotal() {
        return jobPersistenceAssembler.toReport(
            hasAllExecutionRows() ? jobDailyReportMapper.selectLogReportTotal() : jobDailyReportMapper.selectScopedTotal());
    }

    @Override
    public List<JobDailyReport> findBetween(Date from, Date to) {
        List<JobDailyReportDO> rows = hasAllExecutionRows()
            ? jobDailyReportMapper.selectLogReport(from, to) : jobDailyReportMapper.selectScopedReports(from, to);
        return jobPersistenceAssembler.toReports(rows);
    }

    /**
     * 仅明确的全量 READ 规则可以读取无法按执行器拆分的历史日报
     *
     * @return {@code boolean} 是否允许全量执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    private static boolean hasAllExecutionRows() {
        if (!JobDataScopeHolder.isScoped()) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        return JobDataScopeHolder.hasAllExecutionRead();
    }
}
