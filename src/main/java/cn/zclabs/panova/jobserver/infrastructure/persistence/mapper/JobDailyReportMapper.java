/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobDailyReportDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 执行日报的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
@Mapper
public interface JobDailyReportMapper {

    /**
     * 按统计日期插入日报，已存在时更新计数
     *
     * @param xxlJobLogReport 执行日报
     * @return {@code int} 插入或更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    int insertOrUpdate(JobDailyReportDO xxlJobLogReport);

    /**
     * 按日期升序读取指定范围的执行日报
     *
     * @param triggerDayFrom 统计起始日期
     * @param triggerDayTo   统计结束日期
     * @return {@link List} 日期范围内的日报
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    List<JobDailyReportDO> selectLogReport(
        @Param("triggerDayFrom") Date triggerDayFrom,
        @Param("triggerDayTo") Date triggerDayTo);

    /**
     * 汇总全部日报的运行、成功和失败次数
     *
     * @return {@link JobDailyReportDO} 全量汇总计数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    JobDailyReportDO selectLogReportTotal();

    /**
     * 在 READ 范围内汇总现存执行记录
     *
     * @return {@link JobDailyReportDO} 可见记录统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    JobDailyReportDO selectScopedTotal();

    /**
     * 按日汇总 READ 范围内的现存执行记录
     *
     * @param from 统计起始时间
     * @param to   统计结束时间
     * @return {@link List} 按日排序的可见统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    List<JobDailyReportDO> selectScopedReports(@Param("from") Date from, @Param("to") Date to);

}
