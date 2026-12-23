/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire;

/**
 * Misfire Handler
 *
 * @author xuxueli 2020-10-29
 * @since 1.0.0 - 2026-07-12
 */
public abstract class MisfireHandler {

    /**
     * 按过期策略处理一次错过的触发
     *
     * @param jobId 错过触发时间的任务 ID
     * @return {@code boolean} 已按策略处理时为 true，补发未进入触发池时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public abstract boolean handle(final int jobId);

}
