/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobLockMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.MisfireStrategyEnum;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobScheduleManager.RingItem;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 时间环并发消费、事务提交后派发与调度版本校验测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class JobScheduleManagerConcurrencyTest {

    @Test
    @SuppressWarnings("unchecked")
    void removalWaitsForTheInProgressAppendAndIncludesItsJob() throws Exception {
        JobScheduleManager manager = new JobScheduleManager();
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        BlockingList currentSlot = new BlockingList();
        ring.put(10, currentSlot);
        CountDownLatch removing = new CountDownLatch(1);
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var writer = workers.submit(() -> ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, item(99)));
            try {
                assertThat(currentSlot.beforeAdd.await(5, TimeUnit.SECONDS)).isTrue();
                var reader = workers.submit(() -> {
                    removing.countDown();
                    return ring.remove(10).stream().distinct().toList();
                });
                assertThat(removing.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> reader.get(100, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                currentSlot.resume.countDown();
                writer.get(5, TimeUnit.SECONDS);
                assertThat(reader.get(5, TimeUnit.SECONDS)).containsExactly(item(99));
                assertThat(ring).isEmpty();
            } finally {
                currentSlot.resume.countDown();
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void appendAfterRemovalUsesANewSlotForTheNextRingPass() {
        JobScheduleManager manager = new JobScheduleManager();
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, item(98));
        List<RingItem> consumed = ring.remove(10);
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, item(99));
        assertThat(consumed).containsExactly(item(98));
        assertThat(ring.remove(10)).containsExactly(item(99));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectedDueReturnsToTheNextSecondWithoutMergingTheNextDueOfTheSameJob() {
        JobScheduleManager manager = new JobScheduleManager();
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        RingItem rejected = RingItem.of(task(7, 1_000_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));
        RingItem nextDue = RingItem.of(task(7, 1_001_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));

        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 41, nextDue);
        ReflectionTestUtils.invokeMethod(manager, "requeueRejected", rejected, 41, 1_000_500L, false);

        assertThat(ring.get(41).stream().distinct().toList()).containsExactly(nextDue, rejected);
    }

    @Test
    @SuppressWarnings("unchecked")
    void doNothingDueIsDroppedOnceItIsOverdueBeyondThePreReadWindow() {
        JobScheduleManager manager = new JobScheduleManager();
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        long due = 1_000_000L;
        RingItem skipped = RingItem.of(task(7, due, MisfireStrategyEnum.DO_NOTHING, 1L));
        RingItem kept = RingItem.of(task(8, due, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));

        ReflectionTestUtils.invokeMethod(manager, "requeueRejected", skipped, 5, due + JobScheduleManager.PRE_READ_MS, true);
        assertThat(ring.get(5)).containsExactly(skipped);
        ring.clear();

        long overdue = due + JobScheduleManager.PRE_READ_MS + 1;
        ReflectionTestUtils.invokeMethod(manager, "requeueRejected", skipped, 6, overdue, true);
        ReflectionTestUtils.invokeMethod(manager, "requeueRejected", kept, 6, overdue, false);
        assertThat(ring.get(6)).containsExactly(kept);
    }

    @Test
    @SuppressWarnings("unchecked")
    void overdueCompensationDeduplicatesByJobAndScheduleVersion() {
        JobScheduleManager manager = new JobScheduleManager();
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        long now = 2_000_000L;
        RingItem oldPlanOverdue = RingItem.of(task(7, 1_000_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L),
            TriggerTypeEnum.MISFIRE);
        RingItem samePlanLaterOverdue = RingItem.of(task(7, 1_001_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));
        RingItem newPlanOverdue = RingItem.of(task(7, 1_002_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 2L));
        RingItem currentDue = RingItem.of(task(7, now - 1_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));
        RingItem otherJob = RingItem.of(task(8, 1_000_000L, MisfireStrategyEnum.FIRE_ONCE_NOW, 1L));

        for (RingItem item : List.of(oldPlanOverdue, samePlanLaterOverdue, newPlanOverdue, currentDue, otherJob)) {
            ReflectionTestUtils.invokeMethod(manager, "requeueRejected", item, 9, now, false);
        }

        assertThat(ring.get(9)).containsExactly(oldPlanOverdue, newPlanOverdue, currentDue, otherJob);
        assertThat(ring.get(9).getFirst().triggerType()).isEqualTo(TriggerTypeEnum.MISFIRE);
    }

    @Test
    void exceptionRollsBackAndCommitFailurePreventsTriggerAndRingPush() {
        JobScheduleManager manager = new JobScheduleManager();
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        JobLockMapper locks = mock(JobLockMapper.class);
        JobTaskMapper tasks = mock(JobTaskMapper.class);
        JobTriggerPoolManager pools = mock(JobTriggerPoolManager.class);
        TransactionStatus status = new SimpleTransactionStatus();
        long now = System.currentTimeMillis();
        JobTaskDO due = scheduledTask(7, now - 500L, "FIX_RATE", "60", 1L, "DO_NOTHING");

        when(lifecycle.getTransactionManager()).thenReturn(txManager);
        when(lifecycle.getJobLockMapper()).thenReturn(locks);
        when(lifecycle.getJobTaskMapper()).thenReturn(tasks);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(pools);
        when(txManager.getTransaction(any())).thenReturn(status);
        when(tasks.selectScheduleJobs(anyLong(), anyInt())).thenReturn(List.of(due));

        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);

            when(tasks.updateScheduleConditional(any())).thenThrow(new RuntimeException("boom"));
            assertThat(manager.executeScheduleRound(100)).isFalse();
            verify(txManager).rollback(status);
            verify(txManager, never()).commit(any());
            verify(pools, never()).trigger(anyInt(), any(), anyInt(), any(), any(), any());

            doReturn(1).when(tasks).updateScheduleConditional(any());
            doThrow(new RuntimeException("commit boom")).when(txManager).commit(status);
            assertThat(manager.executeScheduleRound(100)).isFalse();
            verify(pools, never()).trigger(anyInt(), any(), anyInt(), any(), any(), any());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void conditionalMatchFiltersConcurrentChangeAndRestoresDoublePreRead() {
        JobScheduleManager manager = new JobScheduleManager();
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        JobLockMapper locks = mock(JobLockMapper.class);
        JobTaskMapper tasks = mock(JobTaskMapper.class);
        JobTriggerPoolManager pools = mock(JobTriggerPoolManager.class);
        TransactionStatus status = new SimpleTransactionStatus();
        long now = System.currentTimeMillis();
        JobTaskDO fast = scheduledTask(7, now - 100L, "FIX_RATE", "1", 3L, "DO_NOTHING");
        JobTaskDO changed = scheduledTask(8, now - 100L, "FIX_RATE", "60", 4L, "DO_NOTHING");
        long fastNext = fast.getTriggerNextTime();
        long changedNext = changed.getTriggerNextTime();

        when(lifecycle.getTransactionManager()).thenReturn(txManager);
        when(lifecycle.getJobLockMapper()).thenReturn(locks);
        when(lifecycle.getJobTaskMapper()).thenReturn(tasks);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(pools);
        when(txManager.getTransaction(any())).thenReturn(status);
        when(tasks.selectScheduleJobs(anyLong(), anyInt())).thenReturn(List.of(fast, changed));
        when(tasks.updateScheduleConditional(argThat(param -> param != null
            && param.id() == 7
            && param.triggerStatus() == 1
            && param.expectedTriggerNextTime() == fastNext
            && param.expectedScheduleVersion() == 3L
            && "FIX_RATE".equals(param.expectedScheduleType())
            && "1".equals(param.expectedScheduleConf())
            && param.expectedMisfireStrategy() == null))).thenReturn(1);
        when(tasks.updateScheduleConditional(argThat(param -> param != null
            && param.id() == 8
            && param.triggerStatus() == 1
            && param.expectedTriggerNextTime() == changedNext
            && param.expectedScheduleVersion() == 4L
            && "FIX_RATE".equals(param.expectedScheduleType())
            && "60".equals(param.expectedScheduleConf())
            && param.expectedMisfireStrategy() == null))).thenReturn(0);
        when(pools.trigger(eq(7), eq(TriggerTypeEnum.CRON), eq(-1), eq(null), eq(null), eq(null))).thenReturn(true);

        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            assertThat(manager.executeScheduleRound(100)).isTrue();
        }

        verify(txManager).commit(status);
        verify(pools).trigger(7, TriggerTypeEnum.CRON, -1, null, null, null);
        verify(pools, never()).trigger(eq(8), any(), anyInt(), any(), any(), any());
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        List<RingItem> queued = ring.values().stream().flatMap(List::stream).toList();
        assertThat(queued).hasSize(1);
        assertThat(queued.getFirst().jobId()).isEqualTo(7);
        assertThat(queued.getFirst().scheduleVersion()).isEqualTo(3L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ringConsumptionDropsInvalidPlansKeepsOrdinaryEditsAndUsesLatestMisfireStrategy() {
        JobScheduleManager manager = new JobScheduleManager();
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        JobTaskMapper tasks = mock(JobTaskMapper.class);
        JobTriggerPoolManager pools = mock(JobTriggerPoolManager.class);
        long now = System.currentTimeMillis();
        when(lifecycle.getJobTaskMapper()).thenReturn(tasks);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(pools);
        when(pools.trigger(anyInt(), any(), anyInt(), any(), any(), any())).thenReturn(true);

        when(tasks.selectScheduleStateById(1)).thenReturn(null);
        when(tasks.selectScheduleStateById(2)).thenReturn(state(2, 0, 5L, "FIRE_ONCE_NOW"));
        when(tasks.selectScheduleStateById(3)).thenReturn(state(3, 1, 6L, "FIRE_ONCE_NOW"));
        when(tasks.selectScheduleStateById(4)).thenReturn(state(4, 1, 5L, "DO_NOTHING"));
        when(tasks.selectScheduleStateById(5)).thenReturn(state(5, 1, 5L, "DO_NOTHING"));
        when(tasks.selectScheduleStateById(6)).thenReturn(state(6, 1, 5L, "FIRE_ONCE_NOW"));

        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, new RingItem(1, now, TriggerTypeEnum.CRON, 5L));
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, new RingItem(2, now, TriggerTypeEnum.CRON, 5L));
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, new RingItem(3, now, TriggerTypeEnum.CRON, 5L));
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10, new RingItem(4, now, TriggerTypeEnum.CRON, 5L));
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10,
            new RingItem(5, now - JobScheduleManager.PRE_READ_MS - 100L, TriggerTypeEnum.CRON, 5L));
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 10,
            new RingItem(6, now - JobScheduleManager.PRE_READ_MS - 100L, TriggerTypeEnum.CRON, 5L));

        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            manager.consumeRingTick(10);
        }

        verify(pools, never()).trigger(eq(1), any(), anyInt(), any(), any(), any());
        verify(pools, never()).trigger(eq(2), any(), anyInt(), any(), any(), any());
        verify(pools, never()).trigger(eq(3), any(), anyInt(), any(), any(), any());
        verify(pools).trigger(4, TriggerTypeEnum.CRON, -1, null, null, null);
        verify(pools, never()).trigger(eq(5), any(), anyInt(), any(), any(), any());
        verify(pools).trigger(6, TriggerTypeEnum.CRON, -1, null, null, null);

        // 触发池拒绝时保留原 scheduleVersion
        when(pools.trigger(eq(4), any(), anyInt(), any(), any(), any())).thenReturn(false);
        ReflectionTestUtils.invokeMethod(manager, "pushTimeRing", 12, new RingItem(4, now, TriggerTypeEnum.CRON, 5L));
        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            manager.consumeRingTick(12);
        }
        Map<Integer, List<RingItem>> ring = (Map<Integer, List<RingItem>>)
            ReflectionTestUtils.getField(manager, "ringData");
        assertThat(ring.get(13)).containsExactly(new RingItem(4, now, TriggerTypeEnum.CRON, 5L));
    }

    private static RingItem item(int jobId) {
        return RingItem.of(task(jobId, 1_000_000L, MisfireStrategyEnum.DO_NOTHING, 0L));
    }

    private static JobTaskDO task(int jobId, long triggerNextTime, MisfireStrategyEnum misfire, long scheduleVersion) {
        JobTaskDO task = new JobTaskDO();
        task.setId(jobId);
        task.setTriggerNextTime(triggerNextTime);
        task.setMisfireStrategy(misfire.name());
        task.setScheduleVersion(scheduleVersion);
        return task;
    }

    private static JobTaskDO scheduledTask(int jobId, long triggerNextTime, String scheduleType, String scheduleConf,
                                           long scheduleVersion, String misfireStrategy) {
        JobTaskDO task = new JobTaskDO();
        task.setId(jobId);
        task.setTriggerStatus(1);
        task.setTriggerNextTime(triggerNextTime);
        task.setScheduleType(scheduleType);
        task.setScheduleConf(scheduleConf);
        task.setScheduleVersion(scheduleVersion);
        task.setMisfireStrategy(misfireStrategy);
        return task;
    }

    private static JobTaskDO state(int jobId, int status, long scheduleVersion, String misfireStrategy) {
        JobTaskDO task = new JobTaskDO();
        task.setId(jobId);
        task.setTriggerStatus(status);
        task.setScheduleVersion(scheduleVersion);
        task.setMisfireStrategy(misfireStrategy);
        return task;
    }

    private static class BlockingList extends ArrayList<RingItem> {

        /** 序列化兼容标识 */
        private static final long serialVersionUID = 1L;
        /** 写方进入追加操作的信号 */
        private final CountDownLatch beforeAdd = new CountDownLatch(1);
        /** 允许写方完成追加的信号 */
        private final CountDownLatch resume = new CountDownLatch(1);

        @Override
        public boolean add(RingItem item) {
            beforeAdd.countDown();
            try {
                if (!resume.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to append");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
            return super.add(item);
        }
    }
}
