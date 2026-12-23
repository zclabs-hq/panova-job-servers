/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeVO;
import cn.zclabs.panova.jobserver.controller.vo.task.JobTaskVO;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;

/**
 * 任务配置的写模型和页面读模型仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public interface JobTaskRepository {

    /**
     * 按主键读取可修改的任务
     *
     * @param id 任务 ID
     * @return {@link JobTask} 任务不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobTask findById(int id);

    /**
     * 按主键读取页面任务，不含代码正文
     *
     * @param id 任务 ID
     * @return {@link JobTaskVO} 任务详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobTaskVO findVOById(int id);

    /**
     * 代码读取权限通过后，读取当前任务源码
     *
     * @param id 任务 ID
     * @return {@link JobCodeVO} 当前代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobCodeVO findGlueVOById(int id);

    /**
     * 按原生条件分页读取任务
     *
     * @param query 分页筛选条件
     * @return {@link RPage} 任务列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    RPage<JobTaskVO> findPage(JobTaskQueryDTO query);

    /**
     * 保存新任务并回写生成的 ID
     *
     * @param task 已校验任务
     * @return {@code int} 生成的任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int save(JobTask task);

    /**
     * 按版本号更新任务配置及下次触发时间
     *
     * @param task       目标任务
     * @param reschedule 是否因调度配置变化更新下次时间并递增调度版本
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateConfiguration(JobTask task, boolean reschedule);

    /**
     * 按版本号更新当前源码及代码修改时间，不递增调度版本
     *
     * @param task 当前任务代码
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateCode(JobTask task);

    /**
     * 按当前状态与版本号更新启停状态与调度时间
     *
     * @param task           调度状态
     * @param expectedStatus 预期的当前调度状态
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateTriggerState(JobTask task, int expectedStatus);

    /**
     * 按版本号删除任务
     *
     * @param id      任务 ID
     * @param version 预期版本号
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int remove(int id, int version);

    /**
     * 统计指定分组的任务数
     *
     * @param groupId 执行器分组 ID
     * @return {@code int} 任务数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int countByGroup(int groupId);

    /**
     * 统计所有任务
     *
     * @return {@code int} 任务数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int countAll();
}
