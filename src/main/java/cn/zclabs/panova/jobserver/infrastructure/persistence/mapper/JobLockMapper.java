/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;


/**
 * 调度行锁的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
@Mapper
public interface JobLockMapper {

    /**
     * 在当前事务中以 FOR UPDATE 锁定全局调度行
     *
     * @return {@link String} 被锁定行的 lock_name
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    String selectScheduleLock();

}
