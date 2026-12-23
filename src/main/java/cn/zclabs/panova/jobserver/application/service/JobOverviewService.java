/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.controller.vo.overview.JobChartVO;
import cn.zclabs.panova.jobserver.controller.vo.overview.JobOverviewVO;
import cn.zclabs.panova.jobserver.domain.model.JobDailyReport;
import cn.zclabs.panova.jobserver.domain.repository.JobDailyReportRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 调度概览用例，统计范围由角色 READ 规则决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Service
@RequiredArgsConstructor
public class JobOverviewService {

    /**
     * 无日报时展示的最近天数
     */
    private static final int EMPTY_CHART_DAYS = 7;

    /**
     * 平台身份检查
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;

    /**
     * 执行日报
     */
    private final JobDailyReportRepository jobDailyReportRepository;

    /**
     * 分组及在线地址
     */
    private final JobExecutorRepository jobExecutorRepository;

    /**
     * 任务数量
     */
    private final JobTaskRepository jobTaskRepository;

    /**
     * 查询可见范围内的调度概览，沿用原生概览的任务、记录成功数和去重地址统计
     *
     * @return {@link JobOverviewVO} 可见范围统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobOverviewVO getOverview() {
        jobResourceAccessGuard.assertPlatform();
        JobDailyReport total = jobDailyReportRepository.findTotal();
        int logCount = total == null ? 0 : total.running() + total.success() + total.failure();
        int successCount = total == null ? 0 : total.success();
        Set<String> addresses = new HashSet<>();
        jobExecutorRepository.findAllVO(null).forEach(group -> {
            if (group.registryList() == null) {
                return;
            }

            addresses.addAll(group.registryList());
        });
        return JobOverviewVO.builder()
            .jobInfoCount(jobTaskRepository.countAll())
            .jobLogCount(logCount)
            .jobLogSuccessCount(successCount)
            .executorCount(addresses.size())
            .build();
    }

    /**
     * 查询给定日期范围内的可见范围内的执行趋势
     *
     * @param startDate 开始日期时间
     * @param endDate   结束日期时间
     * @return {@link JobChartVO} 趋势统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobChartVO getChart(String startDate, String endDate) {
        jobResourceAccessGuard.assertPlatform();
        Date from;
        Date to;
        try {
            from = JobDateUtils.parseDateTime(startDate);
            to = JobDateUtils.parseDateTime(endDate);
        } catch (IllegalArgumentException ex) {
            throw BizException.i18n("job.management.chart-range-invalid");
        }
        if (from.after(to)) {
            throw BizException.i18n("job.management.chart-range-invalid");
        }
        return buildChart(from, to);
    }

    /**
     * 保留原生日报趋势字段和无数据时最近七天的零值序列
     *
     * @param from 开始时间
     * @param to   结束时间
     * @return {@link JobChartVO} 趋势统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private JobChartVO buildChart(Date from, Date to) {
        // 1. 保留原生日报的日期顺序与运行、成功、失败三组计数
        List<String> days = new ArrayList<>();
        List<Integer> running = new ArrayList<>();
        List<Integer> success = new ArrayList<>();
        List<Integer> failure = new ArrayList<>();
        int runningTotal = 0;
        int successTotal = 0;
        int failureTotal = 0;
        List<JobDailyReport> rows = jobDailyReportRepository.findBetween(from, to);
        if (ObjectUtils.isNotEmpty(rows)) {
            for (JobDailyReport row : rows) {
                days.add(JobDateUtils.formatDate(row.day()));
                running.add(row.running());
                success.add(row.success());
                failure.add(row.failure());
                runningTotal += row.running();
                successTotal += row.success();
                failureTotal += row.failure();
            }
        } else {
            // 2. 无日报时沿用最近七天零值占位，并统一上海日期边界
            for (int day = 1 - EMPTY_CHART_DAYS; day <= 0; day++) {
                days.add(JobDateUtils.formatDate(JobDateUtils.addDays(JobDateUtils.now(), day)));
                running.add(0);
                success.add(0);
                failure.add(0);
            }
        }
        return JobChartVO.builder()
            .triggerDayList(days)
            .triggerDayCountRunningList(running)
            .triggerDayCountSucList(success)
            .triggerDayCountFailList(failure)
            .triggerCountRunningTotal(runningTotal)
            .triggerCountSucTotal(successTotal)
            .triggerCountFailTotal(failureTotal)
            .build();
    }
}
