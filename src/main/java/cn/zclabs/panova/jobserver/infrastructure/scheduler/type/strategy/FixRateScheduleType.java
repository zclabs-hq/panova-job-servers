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
import com.xxl.tool.core.DateTool;

import java.util.Date;

/**
 * 按固定秒数计算下一次触发
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-11
 */
public class FixRateScheduleType extends ScheduleType {

    @Override
    public Date generateNextTriggerTime(JobTaskDO jobInfo, Date fromTime) throws Exception {

        // generate next trigger time, fix rate delay
        Date nextTriggerTime = new Date(fromTime.getTime() + Long.parseLong(jobInfo.getScheduleConf()) * 1000L);

        // assign second:
        if (nextTriggerTime.getTime() % 1000 != 0) {
            nextTriggerTime = DateTool.addSeconds(DateTool.setMilliseconds(nextTriggerTime, 0), 1);
        }

        return nextTriggerTime;

    }

}
