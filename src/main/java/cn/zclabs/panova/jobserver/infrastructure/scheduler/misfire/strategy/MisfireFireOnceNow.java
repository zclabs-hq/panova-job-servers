/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.strategy;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.MisfireHandler;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import lombok.extern.slf4j.Slf4j;

/**
 * 调度过期时立即补发一次任务
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-11
 */
@Slf4j
public class MisfireFireOnceNow extends MisfireHandler {


    @Override
    public boolean handle(int jobId) {
        // FIRE_ONCE_NOW 》 trigger
        boolean accepted = JobSchedulerLifecycle.getInstance().getJobTriggerPoolManager().trigger(jobId,
            TriggerTypeEnum.MISFIRE, -1, null, null, null);
        log.warn("过期任务立即补发，jobId={}, accepted={}", jobId, accepted);
        return accepted;
    }

}
