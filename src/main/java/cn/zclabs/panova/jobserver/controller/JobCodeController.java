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
import cn.zclabs.panova.jobserver.application.dto.code.JobCodeSaveDTO;
import cn.zclabs.panova.jobserver.application.service.JobCodeService;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeHistoryVO;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 任务代码与历史版本，按请求检查登录和按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/job/management")
public class JobCodeController {

    /**
     * 任务代码与历史版本用例
     */
    private final JobCodeService jobCodeService;

    /**
     * 读取当前任务代码
     *
     * @param id 任务或记录 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 当前 GLUE 源码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/glue")
    public R<JobCodeVO> glue(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobCodeService.get(id));
    }

    /**
     * 读取任务代码历史
     *
     * @param id 任务或记录 ID
     * @param request 当前用户的数据范围
     * @return {@link R} GLUE 历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/glue/history")
    public R<List<JobCodeHistoryVO>> glueHistory(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobCodeService.listHistory(id));
    }

    /**
     * 保存任务代码并生成历史版本
     *
     * @param id   任务或记录 ID
     * @param request 数据范围与业务参数
     * @return {@link R} 源码保存结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/jobs/{id}/glue/save")
    public R<Void> saveGlue(@PathVariable @Min(1) int id, @Valid @RequestBody JobManagementRequest<JobCodeSaveDTO> request) {
        JobCodeSaveDTO body = request.bindScopeAndGetPayload();
        jobCodeService.save(id, body);
        return R.ok();
    }
}
