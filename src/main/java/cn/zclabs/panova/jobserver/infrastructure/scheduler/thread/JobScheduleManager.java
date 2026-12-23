/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobScheduleUpdateParam;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.MisfireStrategyEnum;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerStatus;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.ScheduleTypeEnum;
import com.xxl.tool.core.CollectionTool;
import com.xxl.tool.core.MapTool;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * @author xuxueli 2019-05-21
 * @since 1.0.0 - 2026-07-12
 */
@Slf4j
public class JobScheduleManager {

    /**
     * pre-read time for scheduler, increase efficiency
     */
    public static final long PRE_READ_MS = 5000;
    /*
     * elegant shutdown wait seconds
     */
    /**
     * 停机等待秒数
     */
    private static final long ELEGANT_SHUTDOWN_WAITING_SECONDS = 10;

    /**
     * 预读调度线程
     */
    private Thread scheduleThread;
    /**
     * 时间环线程
     */
    private Thread ringThread;
    /**
     * 预读线程停止标志
     */
    private volatile boolean scheduleThreadToStop = false;
    /**
     * 时间环线程停止标志
     */
    private volatile boolean ringThreadToStop = false;
    /**
     * 按秒索引的待触发任务环
     */
    private final Map<Integer, List<RingItem>> ringData = new ConcurrentHashMap<>();

    /**
     * 启动调度预读线程和按秒触发的时间环
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public void start() {

        // 1. 重置扫描与时间环停止标志
        scheduleThreadToStop = false;
        ringThreadToStop = false;

        // 2. 扫描线程在数据库锁内预读并回写调度状态
        // checkstyle-allow threadDiscipline XXL-JOB 原生扫描线程，由调度器生命周期启停
        scheduleThread = new Thread(new JobSchedulerTask(() -> {

            // 与下一秒边界对齐
            try {
                TimeUnit.MILLISECONDS.sleep(PRE_READ_MS - System.currentTimeMillis() % 1000);
            } catch (Throwable e) {
                if (!scheduleThreadToStop) {
                    log.error("调度预读启动等待失败", e);
                }
            }
            log.debug("调度扫描线程已就绪");

            // 预读数量按触发池容量估算，沿用原版十倍系数
            int preReadCount = (JobSchedulerLifecycle.getInstance()
                .getTriggerPoolFastMax() + JobSchedulerLifecycle.getInstance().getTriggerPoolSlowMax()) * 10;

            // 1. 在独立事务内取得调度锁并扫描待触发任务
            while (!scheduleThreadToStop) {

                // 执行本轮调度扫描并在提交后派发
                long start = System.currentTimeMillis();
                boolean preReadSuc = executeScheduleRound(preReadCount);
                // 事务结束后再等待下一次扫描
                long cost = System.currentTimeMillis() - start;

                // 扫描后按秒对齐
                // 扫描超过一秒时不再等待
                if (cost < 1000) {
                    try {
                        // 预读成功按秒继续，失败跳过当前周期
                        TimeUnit.MILLISECONDS.sleep((preReadSuc ? 1000 : PRE_READ_MS) - System
                            .currentTimeMillis() % 1000);
                    } catch (Throwable e) {
                        if (!scheduleThreadToStop) {
                            log.error("等待下轮调度扫描失败", e);
                        }
                    }
                }

            }

            log.debug("调度扫描线程已停止");
        }));
        scheduleThread.setDaemon(true);
        scheduleThread.setName("xxl-job, admin JobScheduleHelper#scheduleThread");
        scheduleThread.start();

        // 3. 时间环线程按秒派发已预读任务
        // checkstyle-allow threadDiscipline XXL-JOB 原生时间环线程，由调度器生命周期启停
        ringThread = new Thread(new JobSchedulerTask(() -> {

            while (!ringThreadToStop) {

                // 与秒边界对齐
                try {
                    TimeUnit.MILLISECONDS.sleep(1000 - System.currentTimeMillis() % 1000);
                } catch (Throwable e) {
                    if (!ringThreadToStop) {
                        log.error("时间环对齐秒刻度失败", e);
                    }
                }

                try {
                    int nowSecond = Calendar.getInstance(JobDateUtils.timeZone()).get(Calendar.SECOND);
                    consumeRingTick(nowSecond);
                } catch (Throwable e) {
                    if (!ringThreadToStop) {
                        log.error("时间环处理失败，errorType={}", e.getClass().getSimpleName());
                    }
                }
            }
            log.debug("调度时间环线程已停止");
        }));
        ringThread.setDaemon(true);
        ringThread.setName("xxl-job, admin JobScheduleHelper#ringThread");
        ringThread.start();
    }

    /**
     * 在事务内扫描并更新待调度任务，提交成功后再执行触发、补发或入环
     *
     * @param preReadCount 本轮预读上限
     * @return {@code boolean} 事务提交成功且命中待调度任务时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean executeScheduleRound(int preReadCount) {
        JobSchedulerLifecycle lifecycle = JobSchedulerLifecycle.getInstance();
        PlatformTransactionManager txManager = lifecycle.getTransactionManager();
        JobTaskMapper taskMapper = lifecycle.getJobTaskMapper();
        List<PendingDispatch> pendingDispatches = new ArrayList<>();
        boolean preReadSuccess = true;
        boolean completed = false;
        boolean committed = false;

        // 锁和条件回写必须处于同一事务，提交失败或异常时不派发
        TransactionStatus transactionStatus = null;
        try {
            transactionStatus = txManager.getTransaction(new DefaultTransactionDefinition());

            // 1. 锁定全局调度行，协调多个应用实例
            lifecycle.getJobLockMapper().selectScheduleLock();
            long nowTime = System.currentTimeMillis();

            // 2. 逐条计算下次触发时间并条件回写，仅记录更新成功的任务
            List<JobTaskDO> scheduleList = taskMapper.selectScheduleJobs(nowTime + PRE_READ_MS, preReadCount);
            if (CollectionTool.isNotEmpty(scheduleList)) {
                for (JobTaskDO jobInfo : scheduleList) {
                    PlannedUpdate planned = planScheduleUpdate(jobInfo, nowTime);
                    if (taskMapper.updateScheduleConditional(planned.updateParam()) == 1) {
                        pendingDispatches.add(planned.dispatch());
                    } else {
                        log.debug("任务调度状态已变更，跳过本轮派发，jobId={}", planned.updateParam().id());
                    }
                }
            } else {
                preReadSuccess = false;
            }
            completed = true;
        } catch (Throwable e) {
            if (!scheduleThreadToStop) {
                log.error("调度扫描失败，errorType={}", e.getClass().getSimpleName());
            }
        } finally {
            committed = finishTransaction(txManager, transactionStatus, completed);
        }

        // 3. 事务提交后再派发已更新成功的任务
        if (committed && CollectionTool.isNotEmpty(pendingDispatches)) {
            long dispatchNow = System.currentTimeMillis();
            for (PendingDispatch dispatch : pendingDispatches) {
                dispatchCommitted(dispatch, dispatchNow);
            }
        }
        return committed && preReadSuccess;
    }

    /**
     * 按执行结果提交或回滚调度事务
     *
     * @param txManager         事务管理器
     * @param transactionStatus 当前事务状态，未开启时为 null
     * @param completed         扫描逻辑是否正常完成
     * @return {@code boolean} 事务成功提交时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private boolean finishTransaction(PlatformTransactionManager txManager, TransactionStatus transactionStatus,
                                      boolean completed) {
        if (transactionStatus == null) {
            return false;
        }
        if (completed && !transactionStatus.isRollbackOnly()) {
            try {
                txManager.commit(transactionStatus);
                return true;
            } catch (Throwable e) {
                log.error("调度事务提交失败，errorType={}", e.getClass().getSimpleName());
                return false;
            }
        }
        try {
            txManager.rollback(transactionStatus);
        } catch (Throwable e) {
            log.error("调度事务回滚失败，errorType={}", e.getClass().getSimpleName());
        }
        return false;
    }

    /**
     * 按当前秒及前两个刻度摘取待触发项，消费前复核运行态、调度版本和最新过期策略
     *
     * @param nowSecond 当前秒刻度，取值 0 至 59
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void consumeRingTick(int nowSecond) {
        List<RingItem> ringItemData = new ArrayList<>();
        // 同时读取前两个秒刻度，避免处理跨秒时遗漏任务
        for (int i = 0; i <= 2; i++) {
            List<RingItem> ringItemList = ringData.remove((nowSecond + 60 - i) % 60);
            if (CollectionTool.isNotEmpty(ringItemList)) {
                // 同一任务的同一到期时间与调度版本只保留一个
                List<RingItem> ringItemListDistinct = ringItemList.stream().distinct().toList();
                if (ringItemListDistinct.size() < ringItemList.size()) {
                    log.warn("时间环发现重复任务，second={}, count={}", nowSecond,
                        ringItemList.size() - ringItemListDistinct.size());
                }
                ringItemData.addAll(ringItemListDistinct);
            }
        }
        if (CollectionTool.isEmpty(ringItemData)) {
            return;
        }
        log.debug("时间环触发，second={}, size={}", nowSecond, ringItemData.size());
        for (RingItem item : ringItemData) {
            consumeRingItem(item, nowSecond);
        }
    }

    /**
     * 派发单条时间环任务；仅在任务仍运行且调度版本未变时触发，普通配置修改不影响派发
     *
     * @param item      待消费的时间环项
     * @param nowSecond 当前秒刻度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void consumeRingItem(RingItem item, int nowSecond) {
        try {
            JobSchedulerLifecycle lifecycle = JobSchedulerLifecycle.getInstance();
            JobTaskDO current = lifecycle.getJobTaskMapper().selectScheduleStateById(item.jobId());
            if (current == null || current.getTriggerStatus() != TriggerStatus.RUNNING.getValue()) {
                log.debug("时间环任务已删除或已停用，丢弃触发，jobId={}", item.jobId());
                return;
            }
            long currentScheduleVersion = current.getScheduleVersion();
            if (currentScheduleVersion != item.scheduleVersion()) {
                log.debug("时间环任务调度版本已变更，丢弃旧触发，jobId={}, expected={}, actual={}",
                    item.jobId(), item.scheduleVersion(), currentScheduleVersion);
                return;
            }
            boolean skipWhenOverdue = MisfireStrategyEnum
                .match(current.getMisfireStrategy(), MisfireStrategyEnum.DO_NOTHING) == MisfireStrategyEnum.DO_NOTHING;
            long nowMillis = System.currentTimeMillis();
            if (nowMillis > item.triggerTime() + PRE_READ_MS && skipWhenOverdue) {
                log.warn("时间环任务已超过预读窗口且最新策略为忽略，放弃触发，jobId={}, triggerTime={}",
                    item.jobId(), item.triggerTime());
                return;
            }
            if (!lifecycle.getJobTriggerPoolManager().trigger(item.jobId(),
                item.triggerType(), -1, null, null, null)) {
                requeueRejected(item, (nowSecond + 1) % 60, nowMillis, skipWhenOverdue);
            }
        } catch (Throwable e) {
            log.error("时间环单条任务消费失败，jobId={}, errorType={}", item.jobId(), e.getClass().getSimpleName());
        }
    }

    /**
     * 计算单条任务的下次触发时间与待派发动作，不直接触发
     *
     * @param jobInfo 预读任务
     * @param nowTime 当前扫描时间毫秒值
     * @return {@link PlannedUpdate} 更新条件与提交后派发动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private PlannedUpdate planScheduleUpdate(JobTaskDO jobInfo, long nowTime) {
        int jobId = jobInfo.getId();
        long expectedTriggerNextTime = jobInfo.getTriggerNextTime();
        long expectedScheduleVersion = jobInfo.getScheduleVersion();
        String expectedScheduleType = jobInfo.getScheduleType();
        String expectedScheduleConf = StringUtils.defaultString(jobInfo.getScheduleConf());
        String expectedMisfireStrategy = null;

        MisfireStrategyEnum misfireStrategy = null;
        RingItem directItem = null;
        RingItem ringItem = null;

        if (nowTime > expectedTriggerNextTime + PRE_READ_MS) {
            // 2.1 逾期超过五秒，记录当前过期策略，提交后按策略补发或跳过
            expectedMisfireStrategy = StringUtils.defaultString(jobInfo.getMisfireStrategy());
            misfireStrategy = MisfireStrategyEnum.match(jobInfo.getMisfireStrategy(), MisfireStrategyEnum.DO_NOTHING);
            directItem = RingItem.of(jobInfo, TriggerTypeEnum.MISFIRE);
            refreshNextTriggerTime(jobInfo, new Date());
        } else if (nowTime >= expectedTriggerNextTime) {
            // 2.2 逾期五秒内直接派发；若下次触发仍在五秒内，继续预读入环
            misfireStrategy = MisfireStrategyEnum.match(jobInfo.getMisfireStrategy(), MisfireStrategyEnum.DO_NOTHING);
            directItem = RingItem.of(jobInfo);
            refreshNextTriggerTime(jobInfo, new Date());
            if (jobInfo.getTriggerStatus() == TriggerStatus.RUNNING.getValue()
                && nowTime + PRE_READ_MS > jobInfo.getTriggerNextTime()) {
                ringItem = RingItem.of(jobInfo);
                refreshNextTriggerTime(jobInfo, new Date(jobInfo.getTriggerNextTime()));
            }
        } else {
            // 2.3 预读任务入环并计算下次触发时间
            ringItem = RingItem.of(jobInfo);
            refreshNextTriggerTime(jobInfo, new Date(expectedTriggerNextTime));
        }

        JobScheduleUpdateParam updateParam = new JobScheduleUpdateParam(
            jobId,
            jobInfo.getTriggerLastTime(),
            jobInfo.getTriggerNextTime(),
            jobInfo.getTriggerStatus(),
            expectedTriggerNextTime,
            expectedScheduleVersion,
            expectedScheduleType,
            expectedScheduleConf,
            expectedMisfireStrategy);
        return new PlannedUpdate(updateParam, new PendingDispatch(misfireStrategy, directItem, ringItem));
    }

    /**
     * 事务提交成功后执行该任务对应的补发、立即触发或入环动作
     *
     * @param dispatch    已提交任务的派发动作
     * @param dispatchNow 提交完成后的当前时间毫秒值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void dispatchCommitted(PendingDispatch dispatch, long dispatchNow) {
        int nextSecond = (int) ((dispatchNow / 1000 + 1) % 60);
        RingItem directItem = dispatch.directItem();
        if (directItem != null) {
            boolean skipWhenOverdue = dispatch.misfireStrategy() == MisfireStrategyEnum.DO_NOTHING;
            if (directItem.triggerType() == TriggerTypeEnum.MISFIRE && dispatch.misfireStrategy() != null) {
                if (!dispatch.misfireStrategy().getMisfireHandler().handle(directItem.jobId())) {
                    requeueRejected(directItem, nextSecond, dispatchNow, skipWhenOverdue);
                }
            } else {
                if (!JobSchedulerLifecycle.getInstance().getJobTriggerPoolManager()
                    .trigger(directItem.jobId(), TriggerTypeEnum.CRON, -1, null, null, null)) {
                    requeueRejected(directItem, nextSecond, dispatchNow, skipWhenOverdue);
                }
                log.debug("调度过期后直接触发，jobId={}", directItem.jobId());
            }
        }
        RingItem ringItem = dispatch.ringItem();
        if (ringItem != null) {
            int ringSecond = (int) ((ringItem.triggerTime() / 1000) % 60);
            pushTimeRing(ringSecond, ringItem);
        }
    }

    /**
     * 计算任务的下次触发时间，有后续时间时保持运行态，无法计算时停止自动调度
     *
     * @param jobInfo  预读出的任务，直接改写其触发时间和启停状态，随后条件回写
     * @param fromTime 起算时刻，下次触发时间晚于该时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void refreshNextTriggerTime(JobTaskDO jobInfo, Date fromTime) {
        try {
            // 1. 按任务调度类型计算下一次时间
            ScheduleTypeEnum scheduleTypeEnum = ScheduleTypeEnum.match(jobInfo.getScheduleType(),
                ScheduleTypeEnum.NONE);
            Date nextTriggerTime = scheduleTypeEnum.getScheduleType().generateNextTriggerTime(jobInfo, fromTime);

            // 2. 有后续时间时保持运行态，供五秒内二次预读判断
            if (nextTriggerTime != null) {
                jobInfo.setTriggerStatus(TriggerStatus.RUNNING.getValue());
                jobInfo.setTriggerLastTime(jobInfo.getTriggerNextTime());
                jobInfo.setTriggerNextTime(nextTriggerTime.getTime());
            } else {
                jobInfo.setTriggerStatus(TriggerStatus.STOPPED.getValue());
                jobInfo.setTriggerLastTime(0);
                jobInfo.setTriggerNextTime(0);
                log.error("任务无法计算下次触发时间，jobId={}, scheduleType={}",
                    jobInfo.getId(), jobInfo.getScheduleType());
            }
        } catch (Throwable e) {
            jobInfo.setTriggerStatus(TriggerStatus.STOPPED.getValue());
            jobInfo.setTriggerLastTime(0);
            jobInfo.setTriggerNextTime(0);
            log.error("计算下次触发时间失败，jobId={}, scheduleType={}, errorType={}",
                jobInfo.getId(), jobInfo.getScheduleType(), e.getClass().getSimpleName());
        }
    }

    /**
     * 将到期任务放入时间环的对应刻度
     *
     * @param ringSecond 到期时刻所在分钟内的秒数，取值 0 至 59
     * @param item       待触发的任务、到期时间与调度版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void pushTimeRing(int ringSecond, RingItem item) {
        // 同一刻度的追加与摘取互斥，摘取后的列表不再被扫描线程修改
        ringData.compute(ringSecond, (_, current) -> {
            List<RingItem> ringItemList = Objects.requireNonNullElseGet(current, ArrayList::new);
            ringItemList.add(item);
            return ringItemList;
        });
        log.debug("任务进入时间环，second={}, jobId={}", ringSecond, item.jobId());
    }

    /**
     * 将触发池拒绝的到期任务放回时间环；超出预读窗口后按最新过期策略忽略或合并补发
     *
     * @param item            被触发池拒绝的任务项
     * @param nextSecond      下一秒的刻度
     * @param nowMillis       当前毫秒时间
     * @param skipWhenOverdue 过期策略为忽略时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void requeueRejected(RingItem item, int nextSecond, long nowMillis, boolean skipWhenOverdue) {
        boolean overdue = nowMillis > item.triggerTime() + PRE_READ_MS;
        if (overdue && skipWhenOverdue) {
            log.warn("到期触发持续未进入触发池，按过期忽略策略放弃，jobId={}, triggerTime={}",
                item.jobId(), item.triggerTime());
            return;
        }
        // 同一刻度内的查重与追加互斥，按任务 ID 与调度版本避免旧计划压掉新计划
        ringData.compute(nextSecond, (_, current) -> {
            List<RingItem> ringItemList = Objects.requireNonNullElseGet(current, ArrayList::new);
            boolean compensated = overdue && ringItemList.stream().anyMatch(queued -> queued.jobId() == item.jobId()
                && queued.scheduleVersion() == item.scheduleVersion()
                && nowMillis > queued.triggerTime() + PRE_READ_MS);
            if (!compensated) {
                ringItemList.add(item);
            }
            return ringItemList;
        });
    }

    /**
     * 停止扫描并等待时间环中的任务退出
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public void stop() {

        // 1. 先退出数据库扫描线程
        scheduleThreadToStop = true;
        stopThread(scheduleThread);

        // 已入环任务先尝试正常派发
        boolean hasRingData = false;
        if (MapTool.isNotEmpty(ringData)) {
            for (int second : ringData.keySet()) {
                List<RingItem> ringItemList = ringData.get(second);
                if (CollectionTool.isNotEmpty(ringItemList)) {
                    hasRingData = true;
                    break;
                }
            }
        }
        if (hasRingData) {
            try {
                TimeUnit.SECONDS.sleep(ELEGANT_SHUTDOWN_WAITING_SECONDS);
            } catch (Throwable e) {
                log.error("停机时等待时间环派发失败", e);
            }
        }

        // 2. 再退出时间环线程，保留原等待顺序
        ringThreadToStop = true;
        stopThread(ringThread);

        log.info("调度扫描与时间环管理器已停止");
    }

    /**
     * 留出一秒正常退出时间，再中断并等待线程结束
     *
     * @param thread 待停止的调度线程
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void stopThread(Thread thread) {
        try {
            TimeUnit.SECONDS.sleep(1);
        } catch (Throwable e) {
            log.error("调度线程停机缓冲失败，threadName={}", thread.getName(), e);
        }
        if (thread.getState() != Thread.State.TERMINATED) {
            thread.interrupt();
            try {
                thread.join();
            } catch (Throwable e) {
                log.error("等待调度线程退出失败，threadName={}", thread.getName(), e);
            }
        }
    }

    /**
     * 事务内计算的调度更新条件与提交后派发动作
     *
     * @param updateParam 条件更新参数
     * @param dispatch    提交后待执行的派发动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record PlannedUpdate(JobScheduleUpdateParam updateParam, PendingDispatch dispatch) {
    }

    /**
     * 事务提交后待执行的派发动作
     *
     * @param misfireStrategy 过期策略
     * @param directItem      需立即触发或逾期补发的任务项，无需时为 null
     * @param ringItem        待入环的任务项，无需时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record PendingDispatch(MisfireStrategyEnum misfireStrategy, RingItem directItem, RingItem ringItem) {
    }

    /**
     * 时间环中的一次到期，记录到期时间和调度版本，放回时间环后不会与下一次到期或新计划合并
     *
     * @param jobId           任务 ID
     * @param triggerTime     本次到期的毫秒时间
     * @param triggerType     派发时使用的触发类型
     * @param scheduleVersion 入环时的调度版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    record RingItem(int jobId, long triggerTime, TriggerTypeEnum triggerType, long scheduleVersion) {

        /**
         * 按任务当前的下次触发时间和调度版本生成定时到期
         *
         * @param jobInfo 下次触发时间尚未刷新的任务
         * @return {@link RingItem} 本次到期
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-12
         */
        static RingItem of(JobTaskDO jobInfo) {
            return of(jobInfo, TriggerTypeEnum.CRON);
        }

        /**
         * 按任务当前的下次触发时间和调度版本生成指定触发类型的到期
         *
         * @param jobInfo     下次触发时间尚未刷新的任务
         * @param triggerType 派发时使用的触发类型
         * @return {@link RingItem} 本次到期
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-12
         */
        static RingItem of(JobTaskDO jobInfo, TriggerTypeEnum triggerType) {
            return new RingItem(jobInfo.getId(), jobInfo.getTriggerNextTime(), triggerType,
                jobInfo.getScheduleVersion());
        }
    }

}
