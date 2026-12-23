/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.strategy;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.MisfireHandler;
import lombok.extern.slf4j.Slf4j;

/**
 * 调度过期时不补发任务
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-11
 */
@Slf4j
public class MisfireDoNothing extends MisfireHandler {


    @Override
    public boolean handle(int jobId) {
        log.warn("过期任务跳过补发，jobId={}", jobId);
        return true;
    }

}
