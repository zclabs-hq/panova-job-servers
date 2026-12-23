/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.cron.CronExpression;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.ScheduleType;

import java.util.Date;

/**
 * 按上海时区解析 Cron 并计算下一次触发
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-11
 */
public class CronScheduleType extends ScheduleType {

    @Override
    public Date generateNextTriggerTime(JobTaskDO jobInfo, Date fromTime) throws Exception {
        // generate next trigger time, with cron
        CronExpression expression = new CronExpression(jobInfo.getScheduleConf());
        expression.setTimeZone(JobDateUtils.timeZone());
        return expression.getNextValidTimeAfter(fromTime);
    }

}
