/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorQueryDTO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogGroupVO;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;

import java.util.List;

/**
 * 执行器分组的读写仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
public interface JobExecutorRepository {

    /**
     * 读取分组写模型
     *
     * @param id 分组 ID
     * @return {@link JobExecutor} 不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutor findById(int id);

    /**
     * 按主键读取执行器分组详情
     *
     * @param id 分组 ID
     * @return {@link JobExecutorVO} 不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    JobExecutorVO findVOById(int id);

    /**
     * 按应用名读取分组写模型，应用名唯一
     *
     * @param appName 执行器应用名称
     * @return {@link JobExecutor} 不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutor findByAppName(String appName);

    /**
     * 读取授权范围内的分组
     *
     * @param groupIds 明确授权 ID，null 表示全局，空列表表示无范围
     * @return {@link List} 分组页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    List<JobExecutorVO> findAllVO(List<Integer> groupIds);

    /**
     * 查询授权范围内的现存分组供执行记录筛选
     *
     * @param groupIds 明确授权 ID，null 表示全局，空列表表示无范围
     * @return {@link List} 现存分组的 ID 与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    List<JobLogGroupVO> findLogScopeGroups(List<Integer> groupIds);

    /**
     * 分页读取全局分组，执行器管理页面需要回显令牌
     *
     * @param query 分页条件
     * @return {@link RPage} 分组页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    RPage<JobExecutorVO> findPage(JobExecutorQueryDTO query);

    /**
     * 新增执行器分组
     *
     * @param group 分组配置
     * @return {@code boolean} 是否写入成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    boolean save(JobExecutor group);

    /**
     * 按版本号更新执行器分组并递增版本
     *
     * @param group 分组配置
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int update(JobExecutor group);

    /**
     * 按版本号删除执行器分组
     *
     * @param id      分组 ID
     * @param version 预期版本号
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int remove(int id, int version);

    /**
     * 统计所有执行器分组
     *
     * @return {@code int} 分组数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int countAll();
}
