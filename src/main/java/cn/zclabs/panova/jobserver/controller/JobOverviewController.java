/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller;

import cn.zclabs.panova.jobserver.infrastructure.security.JobManagementRequest;
import cn.zclabs.panova.jobserver.common.core.R;
import cn.zclabs.panova.jobserver.application.dto.overview.JobChartQueryDTO;
import cn.zclabs.panova.jobserver.application.service.JobOverviewService;
import cn.zclabs.panova.jobserver.controller.vo.overview.JobChartVO;
import cn.zclabs.panova.jobserver.controller.vo.overview.JobOverviewVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 可见范围内的调度概览，按请求检查登录和按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/job/management")
public class JobOverviewController {

    /**
     * 可见范围内的调度概览用例
     */
    private final JobOverviewService jobOverviewService;

    /**
     * 读取可见范围内的调度概览
     *
     * @param request 当前用户的数据范围
     * @return {@link R} 全局任务与执行统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/overview")
    public R<JobOverviewVO> overview(@RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobOverviewService.getOverview());
    }

    /**
     * 读取可见范围内的执行趋势
     *
     * @param request 上海时间范围
     * @return {@link R} 指定日期范围的执行趋势
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/overview/chart")
    public R<JobChartVO> chart(@Valid @RequestBody JobManagementRequest<JobChartQueryDTO> request) {
        JobChartQueryDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobOverviewService.getChart(query.startDate(), query.endDate()));
    }
}
