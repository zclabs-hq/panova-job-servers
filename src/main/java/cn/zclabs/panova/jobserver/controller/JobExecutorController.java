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
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorSaveDTO;
import cn.zclabs.panova.jobserver.application.service.JobExecutorService;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 执行器分组管理，按请求检查登录和按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/job/management")
public class JobExecutorController {

    /**
     * 执行器分组管理用例
     */
    private final JobExecutorService jobExecutorService;

    /**
     * 列出当前用户可访问的执行器分组
     *
     * @param request 当前用户的数据范围
     * @return {@link R} 当前操作者可访问的执行器分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/groups/list")
    public R<List<JobExecutorVO>> groups(@RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobExecutorService.list());
    }

    /**
     * 分页查询执行器分组
     *
     * @param request 分页与执行器筛选条件
     * @return {@link R} 执行器分组分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/groups/page")
    public R<RPage<JobExecutorVO>> groupPage(@Valid @RequestBody JobManagementRequest<JobExecutorQueryDTO> request) {
        JobExecutorQueryDTO query = request.bindScopeAndGetPayload();
        return R.ok(jobExecutorService.page(query));
    }

    /**
     * 查询单个执行器分组详情
     *
     * @param id      执行器分组 ID
     * @param request 当前用户的数据范围
     * @return {@link R} 执行器分组详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @PostMapping("/groups/{id}")
    public R<JobExecutorVO> group(@PathVariable @Min(1) int id, @RequestBody JobManagementRequest<Void> request) {
        request.bindScope();
        return R.ok(jobExecutorService.get(id));
    }

    /**
     * 新增执行器分组
     *
     * @param request 数据范围与业务参数
     * @return {@link R} 新建分组 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/groups/create")
    public R<Integer> createGroup(@Valid @RequestBody JobManagementRequest<JobExecutorSaveDTO> request) {
        JobExecutorSaveDTO body = request.bindScopeAndGetPayload();
        return R.ok(jobExecutorService.create(body));
    }

    /**
     * 修改执行器分组
     *
     * @param id      执行器分组 ID
     * @param request 数据范围与业务参数
     * @return {@link R} 分组更新结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/groups/{id}/update")
    public R<Void> updateGroup(@PathVariable @Min(1) int id, @Valid @RequestBody JobManagementRequest<JobExecutorSaveDTO> request) {
        JobExecutorSaveDTO body = request.bindScopeAndGetPayload();
        jobExecutorService.update(id, body);
        return R.ok();
    }

    /**
     * 删除执行器分组
     *
     * @param id      执行器分组 ID
     * @param request 数据范围与版本号
     * @return {@link R} 分组删除结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/groups/{id}/delete")
    public R<Void> removeGroup(@PathVariable @Min(1) int id,
                               @Valid @RequestBody JobManagementRequest<JobVersionDTO> request) {
        JobVersionDTO body = request.bindScopeAndGetPayload();
        jobExecutorService.remove(id, body);
        return R.ok();
    }
}
