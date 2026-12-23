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
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionClearDTO;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.execution.JobLogTailQueryDTO;
import cn.zclabs.panova.jobserver.application.exception.JobOutcomeUnknownException;
import cn.zclabs.panova.jobserver.application.service.JobExecutionService;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobExecutionVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogScopeVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;

/**
 * 执行记录与日志操作，按请求检查登录和按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/job/management")
public class JobExecutionController {

    /**
     * 执行记录与日志操作用例
     */
    private final JobExecutionService jobExecutionService;

    /**
     * 查询可访问的现存和历史执行器分组
     *
     * @param request 当前用户的数据范围
     * @return {@link R} 当前记录查询范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/logs/scope")
    public R<JobLogScopeVO> scope(@RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobExecutionService.getScope());
    }

    /**
     * 分页查询执行记录
     *
     * @param request 分页与历史记录筛选条件
     * @return {@link R} 执行记录分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/logs/page")
    public R<RPage<JobExecutionVO>> logs(@Valid @RequestBody JobManagementRequest<JobExecutionQueryDTO> request) {
        JobExecutionQueryDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobExecutionService.page(query));
    }

    /**
     * 查询执行记录详情
     *
     * @param id 任务或记录 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 执行记录详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/logs/{id}")
    public R<JobExecutionVO> log(@PathVariable @Min(1) long id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobExecutionService.get(id));
    }

    /**
     * 从指定行继续读取执行日志
     *
     * @param id    任务或记录 ID
     * @param request 日志起始行号
     * @return {@link R} 日志行内容与结束标志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/logs/{id}/tail")
    public R<JobLogTailVO> tail(@PathVariable @Min(1) long id, @Valid @RequestBody JobManagementRequest<JobLogTailQueryDTO> request) {
        JobLogTailQueryDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobExecutionService.getTail(id, Objects.requireNonNullElse(query.fromLineNum(), 1)));
    }

    /**
     * 终止当前任务执行
     *
     * @param id 任务或记录 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 执行器终止运行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/logs/{id}/kill")
    public R<Void> kill(@PathVariable @Min(1) long id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        jobExecutionService.kill(id);
        return R.ok();
    }

    /**
     * 按条件清理执行记录
     *
     * @param request 数据范围与业务参数
     * @return {@link R} 执行记录清理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    @PostMapping("/logs/clear")
    public R<Void> clear(@Valid @RequestBody JobManagementRequest<JobExecutionClearDTO> request) {
        JobExecutionClearDTO body = request.bindScopeAndGetPayload();
        jobExecutionService.clear(body);
        return R.ok();
    }

    /**
     * 与执行器的终止通信或结果回写中断后，提示核查执行记录
     *
     * @param ex 结果未知错误
     * @return {@link R} 结果待确认
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ExceptionHandler(JobOutcomeUnknownException.class)
    public R<Void> outcomeUnknown(JobOutcomeUnknownException ex) {
        return R.fail(ResultCode.JOB_KILL_OUTCOME_UNKNOWN,
            ServerI18nUtils.getMessage("job.management.pending"));
    }
}
