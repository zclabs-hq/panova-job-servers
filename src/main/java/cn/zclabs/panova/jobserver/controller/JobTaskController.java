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
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobSchedulePreviewDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskSaveDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskTriggerDTO;
import cn.zclabs.panova.jobserver.application.service.JobTaskService;
import cn.zclabs.panova.jobserver.controller.vo.task.JobTaskVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 任务配置与调度操作，按请求检查登录和按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/job/management")
public class JobTaskController {

    /**
     * 任务配置与调度操作用例
     */
    private final JobTaskService jobTaskService;

    /**
     * 按执行器分组分页查询任务
     *
     * @param request 分页与任务筛选条件
     * @return {@link R} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/page")
    public R<RPage<JobTaskVO>> jobs(@Valid @RequestBody JobManagementRequest<JobTaskQueryDTO> request) {
        JobTaskQueryDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobTaskService.page(query));
    }

    /**
     * 查询任务详情
     *
     * @param id 任务或记录 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 任务配置，不含 GLUE 源码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}")
    public R<JobTaskVO> job(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobTaskService.get(id));
    }

    /**
     * 预览调度表达式的下次触发时间
     *
     * @param request 调度类型与原生配置
     * @return {@link R} 最多五个下次触发时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/next-time")
    public R<List<String>> nextTime(@Valid @RequestBody JobManagementRequest<JobSchedulePreviewDTO> request) {
        JobSchedulePreviewDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobTaskService.listNextTimes(query.scheduleType(), query.scheduleConf()));
    }

    /**
     * 新增任务
     *
     * @param request 数据范围与业务参数
     * @return {@link R} 新建任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/create")
    public R<String> createJob(@Valid @RequestBody JobManagementRequest<JobTaskSaveDTO> request) {
        JobTaskSaveDTO body = request.bindScopeAndGetPayload();
        return R.ok(jobTaskService.create(body));
    }

    /**
     * 修改任务配置
     *
     * @param id      任务 ID
     * @param request 数据范围与业务参数
     * @return {@link R} 配置保存结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/update")
    public R<Void> updateJob(@PathVariable @Min(1) int id, @Valid @RequestBody JobManagementRequest<JobTaskSaveDTO> request) {
        JobTaskSaveDTO body = request.bindScopeAndGetPayload();
        jobTaskService.update(id, body);
        return R.ok();
    }

    /**
     * 删除任务
     *
     * @param id      任务 ID
     * @param request 数据范围与版本号
     * @return {@link R} 删除结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/delete")
    public R<Void> removeJob(@PathVariable @Min(1) int id,
                             @Valid @RequestBody JobManagementRequest<JobVersionDTO> request) {
        JobVersionDTO body = request.bindScopeAndGetPayload();
        jobTaskService.remove(id, body);
        return R.ok();
    }

    /**
     * 启用任务调度
     *
     * @param id      任务 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 启用调度结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/start")
    public R<Void> start(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        jobTaskService.start(id);
        return R.ok();
    }

    /**
     * 停止任务调度
     *
     * @param id      任务 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 停止调度结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/stop")
    public R<Void> stop(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        jobTaskService.stop(id);
        return R.ok();
    }

    /**
     * 手动派发一次任务
     *
     * @param id      任务 ID
     * @param request 数据范围与业务参数
     * @return {@link R} 派发接收结果，不表示执行成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/trigger")
    public R<Void> trigger(@PathVariable @Min(1) int id, @Valid @RequestBody JobManagementRequest<JobTaskTriggerDTO> request) {
        JobTaskTriggerDTO body = request.bindScopeAndGetPayload();
        jobTaskService.trigger(id, body);
        return R.ok();
    }
}
