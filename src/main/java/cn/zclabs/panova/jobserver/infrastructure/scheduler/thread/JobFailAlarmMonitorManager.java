/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.domain.enums.JobAlarmStatus;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.tool.concurrent.CyclicThread;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;

import java.util.List;

/**
 * 轮询失败执行记录并处理重试与告警
 *
 * @author xuxueli 2015-9-1 18:05:56
 * @since 1.0.0 - 2026-07-26
 */
@Slf4j
public class JobFailAlarmMonitorManager {

    /**
     * 失败记录监控线程
     */
    private CyclicThread monitorThread;

    /**
     * 启动失败重试与告警监控线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    public void start() {

        monitorThread = new CyclicThread("JobFailAlarmMonitorHelper#monitorThread", true,
            new JobSchedulerTask(this::monitorFailLogs), 10 * 1000L, true);
        monitorThread.start();
    }

    /**
     * 处理一批失败记录，按原版状态机重试和告警
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    void monitorFailLogs() {
        List<Long> failLogIds = JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
            .selectFailJobLogIds(1000);
        if (ObjectUtils.isEmpty(failLogIds)) {
            return;
        }

        for (long failLogId : failLogIds) {

            // 1. 将本次失败记录标记为处理中
            int lockRet = JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                .updateAlarmStatus(failLogId, JobAlarmStatus.PENDING.getNativeValue(),
                    JobAlarmStatus.LOCKED.getNativeValue());
            if (lockRet < 1) {
                continue;
            }
            boolean retrySubmitted = false;
            try {
                JobExecutionDO log = JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                    .selectById(failLogId);
                // 原执行的成功回调已到达，并已把告警状态改为无需告警
                if (log.getHandleCode() == XxlJobContext.HANDLE_CODE_SUCCESS) {
                    continue;
                }
                JobTaskDO info = JobSchedulerLifecycle.getInstance().getJobTaskMapper().selectById(log
                    .getJobId());

                // 2. 按原次数和分片参数触发失败重试，触发池已满时释放记录，下一轮再处理
                if (log.getExecutorFailRetryCount() > 0) {
                    retrySubmitted = JobSchedulerLifecycle.getInstance().getJobTriggerPoolManager()
                        .retry(failLogId, log.getJobId(), (log.getExecutorFailRetryCount() - 1),
                            log.getExecutorShardingParam(), log.getExecutorParam());
                    if (!retrySubmitted) {
                        JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                            .updateAlarmStatus(failLogId, JobAlarmStatus.LOCKED.getNativeValue(),
                                JobAlarmStatus.PENDING.getNativeValue());
                        continue;
                    }
                    String retryMsg = "<br><br><span style=\"color:#00c0ef;\" > >>>>>>>>>>>"
                        + JobMessageSource.getString("jobconf_trigger_type_retry")
                        + "<<<<<<<<<<< </span><br>";
                    log.setTriggerMsg(log.getTriggerMsg() + retryMsg);
                    JobSchedulerLifecycle.getInstance().getJobExecutionMapper().updateTriggerInfo(log);
                }

                // 3. 按原状态机发送失败告警
                JobAlarmStatus newAlarmStatus;
                if (info != null) {
                    boolean alarmResult = JobSchedulerLifecycle.getInstance().getJobAlarmer().alarm(info, log);
                    newAlarmStatus = alarmResult ? JobAlarmStatus.SUCCEEDED : JobAlarmStatus.FAILED;
                } else {
                    newAlarmStatus = JobAlarmStatus.NOT_REQUIRED;
                }

                JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                    .updateAlarmStatus(failLogId, JobAlarmStatus.LOCKED.getNativeValue(),
                        newAlarmStatus.getNativeValue());
            } catch (RuntimeException ex) {
                release(failLogId, retrySubmitted, ex);
            }
        }
    }

    /**
     * 单条记录处理异常时解除锁定，不影响同批其他记录
     * <p>
     * 重试尚未提交时恢复为待处理，下一轮重新处理；重试已提交时记为告警失败，避免再次重试
     *
     * @param failLogId      失败执行记录 ID
     * @param retrySubmitted 重试是否已进入触发池
     * @param cause          处理异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    private static void release(long failLogId, boolean retrySubmitted, RuntimeException cause) {
        log.error("失败记录处理异常，logId={}, retrySubmitted={}, errorType={}", failLogId, retrySubmitted,
            cause.getClass().getSimpleName());
        try {
            JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                .updateAlarmStatus(failLogId, JobAlarmStatus.LOCKED.getNativeValue(),
                    (retrySubmitted ? JobAlarmStatus.FAILED : JobAlarmStatus.PENDING).getNativeValue());
        } catch (RuntimeException ex) {
            log.error("失败记录解除锁定失败，logId={}, errorType={}", failLogId, ex.getClass().getSimpleName());
        }
    }

    /**
     * 停止失败重试与告警监控线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    public void stop() {
        monitorThread.stop();
    }

}
