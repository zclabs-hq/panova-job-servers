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
import com.xxl.tool.core.CollectionTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 依次执行已注册的任务失败告警
 *
 * @author xuxueli 17/7/13.
 * @since 1.0.0 - 2026-07-25
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class JobAlarmer {

    /**
     * 可用的告警实现
     */
    private final List<JobAlarm> jobAlarmList;

    /**
     * 依次调用已注册的告警实现，只有全部成功才返回成功
     *
     * @param info   当前任务配置
     * @param jobLog 当前执行记录
     * @return {@code boolean} 所有告警是否成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    public boolean alarm(JobTaskDO info, JobExecutionDO jobLog) {

        boolean result = false;
        if (CollectionTool.isNotEmpty(jobAlarmList)) {
            // success means all-success
            result = true;
            for (JobAlarm alarm : jobAlarmList) {
                boolean resultItem = false;
                try {
                    resultItem = alarm.doAlarm(info, jobLog);
                } catch (Exception e) {
                    log.error("调度处理失败，errorType={}", e.getClass().getSimpleName());
                }
                if (!resultItem) {
                    result = false;
                }
            }
        }

        return result;
    }

}
