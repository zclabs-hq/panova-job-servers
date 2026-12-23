/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import com.xxl.job.core.context.XxlJobContext;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 维护原生快慢触发池及超时降级计数
 *
 * @author xuxueli 2018-07-03 21:08:07
 * @since 1.0.0 - 2026-07-12
 */
@Slf4j
public class JobTriggerPoolManager {

    /**
     * 快慢触发池各自保留的核心线程数
     */
    private static final int CORE_THREADS = 10;
    /**
     * 空闲线程的保留秒数
     */
    private static final long KEEP_ALIVE_SECONDS = 60L;
    /**
     * 快速触发队列上限
     */
    private static final int FAST_QUEUE_CAPACITY = 2000;
    /**
     * 慢速触发队列上限
     */
    private static final int SLOW_QUEUE_CAPACITY = 5000;
    /**
     * 一次派发超过此毫秒数计为慢触发
     */
    private static final long SLOW_TRIGGER_THRESHOLD_MS = 500;
    /**
     * 同一分钟超过此次数时切换慢池
     */
    private static final int SLOW_TRIGGER_COUNT_LIMIT = 10;
    /**
     * 停止时等待已入队触发完成的最长秒数
     */
    private static final long STOP_TIMEOUT_SECONDS = 10L;


    // 快池和慢池保留原生容量，队列满时拒绝入队并告知调用方
    /**
     * 快速触发线程池
     */
    private ThreadPoolExecutor fastTriggerPool = null;
    /**
     * 慢速触发线程池
     */
    private ThreadPoolExecutor slowTriggerPool = null;

    /**
     * 按原容量和队列启动快慢触发池，队列满时抛出拒绝异常
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public void start() {
        // checkstyle-allow threadDiscipline XXL-JOB 原生快触发池，由调度器生命周期启停
        fastTriggerPool = new ThreadPoolExecutor(
            CORE_THREADS,
            JobSchedulerLifecycle.getInstance().getTriggerPoolFastMax(),
            KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(FAST_QUEUE_CAPACITY),
            // checkstyle-allow threadDiscipline 快触发池的线程工厂
            r -> new Thread(r, "xxl-job, admin JobTriggerPoolHelper-fastTriggerPool-" + r.hashCode()),
            new ThreadPoolExecutor.AbortPolicy());

        // checkstyle-allow threadDiscipline XXL-JOB 原生慢触发池，由调度器生命周期启停
        slowTriggerPool = new ThreadPoolExecutor(
            CORE_THREADS,
            JobSchedulerLifecycle.getInstance().getTriggerPoolSlowMax(),
            KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(SLOW_QUEUE_CAPACITY),
            // checkstyle-allow threadDiscipline 慢触发池的线程工厂
            r -> new Thread(r, "xxl-job, admin JobTriggerPoolHelper-slowTriggerPool-" + r.hashCode()),
            new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * 停止接收新的触发，已入队的触发最多再派发十秒
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public void stop() {

        fastTriggerPool.shutdown();
        slowTriggerPool.shutdown();
        awaitTermination(fastTriggerPool);
        awaitTermination(slowTriggerPool);
        log.info("任务触发线程池已关闭");
    }

    /**
     * 等待已调用 shutdown 的线程池处理完队列，超时或被中断时中断剩余任务
     *
     * @param pool 已停止接收新任务的线程池
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    static void awaitTermination(ThreadPoolExecutor pool) {
        try {
            if (!pool.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                List<Runnable> dropped = pool.shutdownNow();
                log.warn("线程池停止等待超时，中断剩余任务，dropped={}", dropped.size());
            }
        } catch (InterruptedException ex) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }


    // 一分钟窗口内的任务超时计数
    /**
     * ms > min
     */
    private volatile long minTim = System.currentTimeMillis() / TimeUnit.MINUTES.toMillis(1);
    /**
     * 按任务统计的超时次数
     */
    private final ConcurrentMap<Integer, AtomicInteger> jobTimeoutCountMap = new ConcurrentHashMap<>();


    /**
     * 根据一分钟内的派发超时次数选择快池或慢池
     *
     * @param jobId                 任务标识
     * @param triggerType           触发来源
     * @param failRetryCount        失败重试次数，负数时使用任务配置
     *                              >=0: use this param
     *                              &lt;0: use param from job info config
     * @param executorShardingParam 指定的分片参数
     * @param executorParam         本次执行参数
     *                              null: use job param
     *                              not null: cover job param
     * @param addressList           指定的执行器地址，为 null 时使用分组地址
     * @return {@code boolean} 进入触发池时为 true，队列已满或线程池已停止时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public boolean trigger(final int jobId,
                           final TriggerTypeEnum triggerType,
                           final int failRetryCount,
                           final String executorShardingParam,
                           final String executorParam,
                           final String addressList) {
        return submit(jobId, triggerType, failRetryCount, executorShardingParam, executorParam, addressList, 0L);
    }

    /**
     * 提交失败重试，派发前再确认原执行仍未成功
     *
     * @param failLogId             失败的原执行记录 ID
     * @param jobId                 任务标识
     * @param failRetryCount        本次重试后剩余的重试次数
     * @param executorShardingParam 原执行的分片参数
     * @param executorParam         上一次执行使用的参数
     * @return {@code boolean} 进入触发池时为 true，队列已满或线程池已停止时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public boolean retry(final long failLogId,
                         final int jobId,
                         final int failRetryCount,
                         final String executorShardingParam,
                         final String executorParam) {
        return submit(jobId, TriggerTypeEnum.RETRY, failRetryCount, executorShardingParam, executorParam, null,
            failLogId);
    }

    /**
     * 选择快池或慢池提交触发
     *
     * @param jobId                 任务标识
     * @param triggerType           触发来源
     * @param failRetryCount        失败重试次数，负数时使用任务配置
     * @param executorShardingParam 指定的分片参数
     * @param executorParam         本次执行参数
     * @param addressList           指定的执行器地址
     * @param retryOfLogId          失败重试对应的原执行记录 ID，非重试时为 0
     * @return {@code boolean} 进入触发池时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private boolean submit(final int jobId,
                           final TriggerTypeEnum triggerType,
                           final int failRetryCount,
                           final String executorShardingParam,
                           final String executorParam,
                           final String addressList,
                           final long retryOfLogId) {

        // 1. 默认使用快速触发池
        ThreadPoolExecutor triggerPool_ = fastTriggerPool;
        AtomicInteger jobTimeoutCount = jobTimeoutCountMap.get(jobId);

        // 2. 同一分钟超时超过十次时切换慢池
        if (jobTimeoutCount != null && jobTimeoutCount.get() > SLOW_TRIGGER_COUNT_LIMIT) {
            triggerPool_ = slowTriggerPool;
        }

        // 3. 异步提交触发请求
        JobSchedulerTask triggerTask = new JobSchedulerTask(new Runnable() {
            @Override
            public void run() {

                long start = System.currentTimeMillis();

                try {
                    // 原执行的成功回调晚于失败巡检到达时，不再发出重试
                    if (retryOfLogId > 0 && succeeded(retryOfLogId)) {
                        log.info("原执行已成功，跳过尚未派发的失败重试，logId={}", retryOfLogId);
                        return;
                    }
                    // 调用原生触发器派发任务
                    JobSchedulerLifecycle.getInstance().getJobTrigger().trigger(jobId, triggerType,
                        failRetryCount, executorShardingParam, executorParam, addressList);
                } catch (Throwable e) {
                    log.error("调度处理失败，errorType={}", e.getClass().getSimpleName());
                } finally {

                    // 重新检查一分钟窗口
                    long minTim_now = System.currentTimeMillis() / TimeUnit.MINUTES.toMillis(1);
                    if (minTim != minTim_now) {
                        minTim = minTim_now;
                        jobTimeoutCountMap.clear();
                    }

                    // 更新当前任务的超时次数
                    long cost = System.currentTimeMillis() - start;
                    // 一次派发超过500毫秒记为慢触发
                    if (cost > SLOW_TRIGGER_THRESHOLD_MS) {
                        AtomicInteger timeoutCount = jobTimeoutCountMap.putIfAbsent(jobId, new AtomicInteger(1));
                        if (timeoutCount != null) {
                            timeoutCount.incrementAndGet();
                        }
                    }

                }

            }

            @Override
            public String toString() {
                return "Job Runnable, jobId:" + jobId;
            }
        });

        // 4. 队列满或线程池已停止时不入队，由调用方提示或稍后再试
        try {
            triggerPool_.execute(triggerTask);
            return true;
        } catch (RejectedExecutionException ex) {
            log.error("触发池已满或已停止，任务未入队，jobId={}, triggerType={}", jobId, triggerType);
            return false;
        }
    }

    /**
     * 读取原执行记录的最新处理结果
     *
     * @param logId 原执行记录 ID
     * @return {@code boolean} 原执行已成功时为 true，记录不存在时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private static boolean succeeded(long logId) {
        JobExecutionDO origin = JobSchedulerLifecycle.getInstance().getJobExecutionMapper().selectById(logId);
        return origin != null && origin.getHandleCode() == XxlJobContext.HANDLE_CODE_SUCCESS;
    }

}
