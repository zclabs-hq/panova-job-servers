/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobExecutionVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;

import java.util.Date;
import java.util.List;

/**
 * 执行记录查询与清理仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public interface JobExecutionRepository {

    /**
     * 列出授权范围内历史记录实际使用的分组 ID
     *
     * @param groupIds 明确授权 ID，null 表示全局，空列表表示无范围
     * @return {@link List} 去重且排序的历史分组 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<Integer> findHistoricalGroupIds(List<Integer> groupIds);

    /**
     * 按主键读取历史执行记录
     *
     * @param id 执行记录 ID
     * @return {@link JobExecution} 不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecution findById(long id);

    /**
     * 按实际历史记录读取详情
     *
     * @param id 执行记录 ID
     * @return {@link JobExecutionVO} 页面详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecutionVO findVOById(long id);

    /**
     * 按分组、任务与时间范围分页查询执行记录
     *
     * @param query 分页筛选条件
     * @return {@link RPage} 执行记录页面
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    RPage<JobExecutionVO> findPage(JobExecutionQueryDTO query);

    /**
     * 更新执行结果；终止成功后仍交由原生完成器处理
     *
     * @param execution 执行记录
     * @return {@code boolean} 是否更新成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    boolean update(JobExecution execution);

    /**
     * 删除指定任务的全部执行记录
     *
     * @param jobId 任务 ID
     * @return {@code int} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int removeByJobId(int jobId);

    /**
     * 查询符合原生清理条件的一批记录 ID
     *
     * @param groupId   分组 ID
     * @param jobId     任务 ID
     * @param before    时间上限，可为空
     * @param keepCount 保留的最近记录数，零表示不按数量
     * @return {@link List} 最多一千条 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<Long> findClearIds(int groupId, int jobId, Date before, int keepCount);

    /**
     * 批量清理已确定的执行记录
     *
     * @param ids 执行记录 ID
     * @return {@code int} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int removeAll(List<Long> ids);
}
