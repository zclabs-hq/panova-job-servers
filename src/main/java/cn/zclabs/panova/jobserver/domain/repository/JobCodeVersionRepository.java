/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeHistoryVO;
import cn.zclabs.panova.jobserver.domain.entity.JobCodeVersion;

import java.util.List;

/**
 * GLUE 代码版本仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public interface JobCodeVersionRepository {

    /**
     * 读取任务的历史代码版本
     *
     * @param jobId 任务 ID
     * @return {@link List} 历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<JobCodeHistoryVO> findVOByJobId(int jobId);

    /**
     * 保存一次代码版本
     *
     * @param version 代码版本
     * @return {@code boolean} 是否保存成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    boolean save(JobCodeVersion version);

    /**
     * 只保留任务最近的指定数量版本
     *
     * @param jobId 任务 ID
     * @param keep  最近保留数量
     * @return {@code int} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int removeOld(int jobId, int keep);

    /**
     * 删除任务全部代码历史
     *
     * @param jobId 任务 ID
     * @return {@code int} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int removeByJobId(int jobId);
}
