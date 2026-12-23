/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.ScheduleType;

import java.util.Date;

/**
 * 不生成后续触发时间的调度类型
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-11
 */
public class NoneScheduleType extends ScheduleType {

    @Override
    public Date generateNextTriggerTime(JobTaskDO jobInfo, Date fromTime) throws Exception {
        // generate none trigger-time
        return null;
    }

}
