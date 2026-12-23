/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import cn.zclabs.panova.jobserver.domain.model.JobDailyReport;

import java.util.Date;
import java.util.List;

/**
 * 执行日报的全局统计查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public interface JobDailyReportRepository {

    /**
     * 汇总全部日报
     *
     * @return {@link JobDailyReport} 无数据时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    JobDailyReport findTotal();

    /**
     * 查询指定时间范围的日报
     *
     * @param from 开始时间
     * @param to   结束时间
     * @return {@link List} 每日统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    List<JobDailyReport> findBetween(Date from, Date to);
}
