/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.complete;

import com.google.common.primitives.Ints;
import cn.zclabs.panova.jobserver.common.constants.Chars;
import org.springframework.transaction.annotation.Transactional;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.openapi.admin.dto.CallbackData;
import com.xxl.tool.core.StringTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 串行完成执行记录，仅在完成事务提交后派发子任务
 *
 * @author xuxueli 2020-10-30 20:43:10
 * @since 1.0.0 - 2026-07-18
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class JobCompleter {

    /**
     * 执行结果消息的最大字符数
     */
    private static final int MAX_HANDLE_MESSAGE_LENGTH = 15000;

    /**
     * 执行记录 Mapper
     */
    private final JobExecutionMapper jobExecutionMapper;

    /**
     * 任务 Mapper
     */
    private final JobTaskMapper jobTaskMapper;

    /**
     * 以数据库行锁协调回调、丢失结果补偿和人工终止，完成后的结果不再覆盖
     * 子任务在提交后入队，进程崩溃或入队失败仍需单独补偿，不保证数据库与执行器之间只执行一次
     *
     * @param result 当前执行结果，只采用结果字段，任务身份以锁定记录为准
     * @return {@code int} 更新行数，零表示记录不存在或已完成
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Transactional(rollbackFor = Exception.class)
    public int complete(JobExecutionDO result) {
        // 1. 在同一数据库事务中锁定执行记录，防止多个应用实例重复处理
        JobExecutionDO current = jobExecutionMapper.selectByIdForUpdate(result.getId());
        if (current == null || current.getHandleCode() > 0) {
            return 0;
        }

        // 2. 从当前记录确定任务身份，保存本次结果和提交后需要派发的子任务快照
        current.setHandleTime(result.getHandleTime());
        current.setHandleCode(result.getHandleCode());
        current.setHandleMsg(StringUtils.defaultString(result.getHandleMsg()));
        return saveLockedResult(current);
    }

    /**
     * 在行锁内核对回调归属并保存结果，重复回调只确认已经提交的终态，不再派发子任务
     *
     * @param groupId 已认证的执行器分组
     * @param callback 单条执行结果
     * @return {@code boolean} 结果已保存或同分组的记录已完成
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean completeCallback(int groupId, CallbackData callback) {
        JobExecutionDO current = jobExecutionMapper.selectByIdForUpdate(callback.getLogId());
        if (current == null || current.getJobGroup() != groupId) {
            return false;
        }
        if (current.getHandleCode() > 0) {
            return true;
        }
        String previous = current.getHandleMsg();
        current.setHandleTime(new Date());
        current.setHandleCode(callback.getHandleCode());
        current.setHandleMsg((previous == null ? "" : previous + "<br>") + StringUtils.defaultString(callback.getHandleMsg()));
        if (saveLockedResult(current) != 1) {
            throw new IllegalStateException("回调终态未能写入锁定的执行记录");
        }
        return true;
    }

    /**
     * 写入已锁定的记录，事务提交后才派发子任务
     *
     * @param current 已赋值终态的锁定记录
     * @return {@code int} 成功写入的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private int saveLockedResult(JobExecutionDO current) {
        List<Integer> childJobIds = prepareChildJobs(current);
        if (current.getHandleMsg().length() > MAX_HANDLE_MESSAGE_LENGTH) {
            current.setHandleMsg(current.getHandleMsg().substring(0, MAX_HANDLE_MESSAGE_LENGTH));
        }
        int updated = jobExecutionMapper.updateHandleInfo(current);
        if (updated == 0 || childJobIds.isEmpty()) {
            return updated;
        }

        // 3. 完成事务回滚时不派发，提交后不再查库或改写父任务结果
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dispatchChildJobs(current.getId(), childJobIds);
            }
        });
        return updated;
    }

    /**
     * 在完成事务内读取子任务配置，消息只说明提交后待派发，不预先宣称已执行
     *
     * @param execution 使用锁定任务身份的执行结果
     * @return {@link List} 不可变的子任务标识快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private List<Integer> prepareChildJobs(JobExecutionDO execution) {
        // 1. 仅为成功的父任务读取子任务配置，不在此处派发
        if (execution.getHandleCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
            return List.of();
        }
        JobTaskDO task = jobTaskMapper.selectById(execution.getJobId());
        if (task == null || StringTool.isBlank(task.getChildJobId())) {
            return List.of();
        }

        // 2. 跳过自身引用，收集有效子任务，并将待派发或配置错误的说明记入父记录
        List<Integer> childJobIds = new ArrayList<>();
        StringBuilder childMessage = new StringBuilder(execution.getHandleMsg());
        String[] configuredIds = task.getChildJobId().split(Chars.COMMA);
        for (int index = 0; index < configuredIds.length; index++) {
            int childJobId = parseChildJobId(configuredIds[index]);
            if (childJobId == execution.getJobId()) {
                continue;
            }
            if (childJobId > 0) {
                childJobIds.add(childJobId);
                childMessage.append(MessageFormat.format(JobMessageSource.getString("jobconf_callback_child_pending"),
                    index + 1, configuredIds.length, childJobId));
            } else {
                childMessage.append(MessageFormat.format(JobMessageSource.getString("jobconf_callback_child_msg2"),
                    index + 1, configuredIds.length, configuredIds[index]));
            }
        }
        execution.setHandleMsg(childMessage.toString());
        return List.copyOf(childJobIds);
    }

    /**
     * 解析单个子任务 ID，非法 ID 只影响对应条目
     * <p>
     * 管理端写入时已由 {@code JobTaskWriteGuard} 校验，这里只处理直接修改数据库产生的非法值
     *
     * @param configuredId 逗号分隔配置中的单个 ID
     * @return {@code int} 正整数任务 ID，无效配置返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static int parseChildJobId(String configuredId) {
        return Objects.requireNonNullElse(Ints.tryParse(configuredId), -1);
    }

    /**
     * 事务提交后逐个入队，单个子任务提交失败不阻断其余条目，也不覆盖父任务真实结果
     * 未进入触发池的子任务追加到父记录的处理说明
     *
     * @param logId       已提交的父执行记录 ID
     * @param childJobIds 完成事务内形成的子任务快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private void dispatchChildJobs(long logId, List<Integer> childJobIds) {
        // 1. 逐个提交子任务，单条失败只记录原因，继续处理其余子任务
        StringBuilder rejected = new StringBuilder();
        for (int childJobId : childJobIds) {
            boolean accepted;
            try {
                accepted = JobSchedulerLifecycle.getInstance().getJobTriggerPoolManager().trigger(childJobId,
                    TriggerTypeEnum.PARENT, -1, null, null, null);
            } catch (RuntimeException ex) {
                log.error("子任务提交失败，logId={}, childJobId={}, errorType={}",
                    logId, childJobId, ex.getClass().getSimpleName());
                accepted = false;
            }
            if (!accepted) {
                rejected.append(MessageFormat.format(JobMessageSource.getString("jobconf_callback_child_rejected"),
                    childJobId));
            }
        }

        // 2. 将未入队的子任务追加到父记录说明，不改写父任务的执行结果
        if (rejected.isEmpty()) {
            return;
        }
        try {
            jobExecutionMapper.updateHandleMsgAppend(logId, rejected.toString());
        } catch (RuntimeException ex) {
            log.error("子任务派发结果写入失败，logId={}, errorType={}", logId, ex.getClass().getSimpleName());
        }
    }
}
