/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobDailyReportDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import com.xxl.tool.concurrent.CyclicThread;
import org.apache.commons.lang3.ObjectUtils;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 汇总最近三天执行日报并清理到期日志
 *
 * @author xuxueli 2019-11-22
 * @since 1.0.0 - 2026-07-26
 */
public class JobLogReportManager {


    /**
     * 日报与清理线程
     */
    private CyclicThread logReportThread;
    /**
     * 上次日志清理时间
     */
    private AtomicLong lastCleanLogTime;

    /**
     * 启动日报汇总与数据库日志清理线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    public void start() {

        lastCleanLogTime = new AtomicLong(0);

        // 报表和清理继续共用原生周期线程
        logReportThread = new CyclicThread("JobLogReportHelper#logReportThread", true, new JobSchedulerTask(() -> {

            // 1. 每轮重新汇总最近三天的执行记录
            for (int i = 0; i < 3; i++) {

                // 用上海日界线确定统计窗口
                Calendar itemDay = Calendar.getInstance(JobDateUtils.timeZone());
                itemDay.add(Calendar.DAY_OF_MONTH, -i);
                itemDay.set(Calendar.HOUR_OF_DAY, 0);
                itemDay.set(Calendar.MINUTE, 0);
                itemDay.set(Calendar.SECOND, 0);
                itemDay.set(Calendar.MILLISECOND, 0);

                Date todayFrom = itemDay.getTime();

                itemDay.set(Calendar.HOUR_OF_DAY, 23);
                itemDay.set(Calendar.MINUTE, 59);
                itemDay.set(Calendar.SECOND, 59);
                itemDay.set(Calendar.MILLISECOND, 999);

                Date todayTo = itemDay.getTime();

                // 初始化当前统计日的计数
                JobDailyReportDO xxlJobLogReport = new JobDailyReportDO();
                xxlJobLogReport.setTriggerDay(todayFrom);
                xxlJobLogReport.setRunningCount(0);
                xxlJobLogReport.setSucCount(0);
                xxlJobLogReport.setFailCount(0);
                xxlJobLogReport.setUpdateTime(new Date());

                // 从执行记录聚合计数
                Map<String, Object> triggerCountMap = JobSchedulerLifecycle.getInstance()
                    .getJobExecutionMapper().selectLogReport(todayFrom, todayTo);
                if (ObjectUtils.isNotEmpty(triggerCountMap)) {
                    int triggerDayCount = triggerCountMap.containsKey("triggerDayCount") ? Integer
                        .parseInt(String.valueOf(triggerCountMap.get("triggerDayCount"))) : 0;
                    int triggerDayCountRunning = triggerCountMap
                        .containsKey("triggerDayCountRunning") ? Integer.parseInt(String
                        .valueOf(triggerCountMap.get("triggerDayCountRunning"))) : 0;
                    int triggerDayCountSuc = triggerCountMap.containsKey("triggerDayCountSuc") ? Integer
                        .parseInt(String.valueOf(triggerCountMap.get("triggerDayCountSuc"))) : 0;
                    int triggerDayCountFail = triggerDayCount - triggerDayCountRunning - triggerDayCountSuc;

                    xxlJobLogReport.setRunningCount(triggerDayCountRunning);
                    xxlJobLogReport.setSucCount(triggerDayCountSuc);
                    xxlJobLogReport.setFailCount(triggerDayCountFail);
                }

                // 按日期执行原生 UPSERT
                JobSchedulerLifecycle.getInstance().getJobDailyReportMapper().insertOrUpdate(xxlJobLogReport);
            }

            // 2. 启用保留天数时，每天最多清理一次
            if (JobSchedulerLifecycle.getInstance().getLogRetentionDays() > 0
                && System.currentTimeMillis() - lastCleanLogTime.longValue() > 24 * 60 * 60 * 1000) {

                // 按上海日期计算清理截止零点
                Calendar expiredDay = Calendar.getInstance(JobDateUtils.timeZone());
                expiredDay.add(Calendar.DAY_OF_MONTH,
                    -1 * JobSchedulerLifecycle.getInstance().getLogRetentionDays());
                expiredDay.set(Calendar.HOUR_OF_DAY, 0);
                expiredDay.set(Calendar.MINUTE, 0);
                expiredDay.set(Calendar.SECOND, 0);
                expiredDay.set(Calendar.MILLISECOND, 0);
                Date clearBeforeTime = expiredDay.getTime();

                // 每批最多删除一千条到期记录
                List<Long> logIds;
                do {
                    logIds = JobSchedulerLifecycle.getInstance().getJobExecutionMapper()
                        .selectClearLogIds(0, 0, clearBeforeTime, 0, 1000);
                    if (ObjectUtils.isNotEmpty(logIds)) {
                        JobSchedulerLifecycle.getInstance().getJobExecutionMapper().deleteByIds(logIds);
                    }
                } while (ObjectUtils.isNotEmpty(logIds));

                // 清理完成后推进下次检查时间
                lastCleanLogTime.set(System.currentTimeMillis());
            }

        }), 60 * 1000L, true);
        logReportThread.start();

    }

    /**
     * 停止日报汇总与数据库日志清理线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    public void stop() {
        logReportThread.stop();
    }

}
