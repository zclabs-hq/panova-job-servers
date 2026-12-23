/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;

/**
 * @author xuxueli 2020-01-19
 * @since 1.0.0 - 2026-07-25
 */
public interface JobAlarm {

    /**
     * job alarm
     *
     * @param info   当前任务配置
     * @param jobLog 当前失败的执行记录
     * @return {@code boolean} 告警是否发送成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    boolean doAlarm(JobTaskDO info, JobExecutionDO jobLog);

}
