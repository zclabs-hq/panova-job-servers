/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.type;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;

import java.util.Date;

/**
 * Schedule Type
 *
 * @author xuxueli 2020-10-29
 * @since 1.0.0 - 2026-07-11
 */
public abstract class ScheduleType {

    /**
     * 按调度类型计算下一次触发时刻
     *
     * @param jobInfo  任务配置，读取其中的调度类型配置
     * @param fromTime 起算时刻
     * @return {@link Date} 下一次触发时刻，无后续触发时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public abstract Date generateNextTriggerTime(JobTaskDO jobInfo, Date fromTime) throws Exception;

}
