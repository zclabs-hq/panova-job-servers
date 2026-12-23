/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import java.util.ArrayList;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.openapi.admin.dto.CallbackData;
import com.xxl.tool.concurrent.CyclicThread;
import com.xxl.tool.core.DateTool;
import com.xxl.tool.response.Response;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;

import java.util.Date;
import java.util.List;

/**
 * 处理 Executor 回调与结果丢失补偿
 *
 * @author xuxueli 2015-9-1 18:05:56
 * @since 1.0.0 - 2026-07-19
 */
@Slf4j
public class JobCompletionManager {


    /** 批次处理完成，但部分记录已删除或不属于该分组，data 列出这些执行记录的 ID */
    private static final int CALLBACK_GONE = 410;

    /**
     * 结果丢失监控线程
     */
    private CyclicThread jobMonitorThread;

    /**
     * 启动结果丢失监控
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void start() {

        jobMonitorThread = new CyclicThread("JobCompleteHelper#jobMonitorThread", true, new JobSchedulerTask(() -> {
            // 任务运行超过10分钟且执行器离线时，将丢失的结果标记为失败
            Date losedTime = DateTool.addMinutes(new Date(), -10);
            List<Long> losedJobIds = JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                .selectLostJobIds(losedTime);

            if (ObjectUtils.isEmpty(losedJobIds)) {
                return;
            }

            for (Long logId : losedJobIds) {

                JobExecutionDO jobLog = new JobExecutionDO();
                jobLog.setId(logId);

                jobLog.setHandleTime(new Date());
                jobLog.setHandleCode(XxlJobContext.HANDLE_CODE_FAIL);
                jobLog.setHandleMsg(JobMessageSource.getString("joblog_lost_fail"));

                JobSchedulerLifecycle.getInstance().getJobCompleter().complete(jobLog);
            }
        }), 60 * 1000L, true);
        jobMonitorThread.start();

    }

    /**
     * 停止结果丢失监控
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void stop() {

        jobMonitorThread.stop();
    }


    /**
     * 逐条提交执行结果，整批确认后执行器才能删除本地副本
     *
     * @param executorGroupId  已通过令牌认证的执行器分组 ID
     * @param callbackDataList 回调数据
     * @return {@link Response} 回调处理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> callback(int executorGroupId, List<CallbackData> callbackDataList) {

        var completer = JobSchedulerLifecycle.getInstance().getJobCompleter();
        List<Long> unmatched = new ArrayList<>();
        for (CallbackData item : callbackDataList) {
            try {
                // 每条结果独立提交，整批重发时已完成的记录会直接确认
                if (item == null || item.getLogId() <= 0) {
                    return Response.ofFail(ServerI18nUtils.getMessage("job.callback.unconfirmed"));
                }
                if (item.getHandleCode() <= 0 || !completer.completeCallback(executorGroupId, item)) {
                    unmatched.add(item.getLogId());
                }
            } catch (RuntimeException ex) {
                log.error("执行结果写入失败，等待执行器补发，logId={}", item.getLogId(), ex);
                return Response.ofFail(ServerI18nUtils.getMessage("job.callback.unconfirmed"));
            }
        }
        // 只有其余事务均已提交才返回失配清单，通信中断或写库异常仍走整批重试
        return unmatched.isEmpty() ? Response.ofSuccess()
            : Response.of(CALLBACK_GONE, ServerI18nUtils.getMessage("job.callback.unmatched"), ServerUtils.toJson(unmatched));
    }
}
