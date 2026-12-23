/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobCodeVersionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * GLUE 版本的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Mapper
public interface JobCodeVersionMapper {

    /**
     * 保存一条 GLUE 代码历史并回填主键
     *
     * @param xxlJobLogGlue GLUE 版本
     * @return {@code int} 插入行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int insert(JobCodeVersionDO xxlJobLogGlue);

    /**
     * 按 ID 倒序读取指定任务的 GLUE 版本
     *
     * @param jobId 任务标识
     * @return {@link List} 代码历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<JobCodeVersionDO> selectByJobId(@Param("jobId") int jobId);

    /**
     * 按更新时间保留最近的指定版本数，删除其余历史
     *
     * @param jobId 任务标识
     * @param limit 保留版本数量
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int deleteOld(@Param("jobId") int jobId, @Param("limit") int limit);

    /**
     * 删除指定任务的全部 GLUE 历史
     *
     * @param jobId 任务标识
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int deleteByJobId(@Param("jobId") int jobId);

}
