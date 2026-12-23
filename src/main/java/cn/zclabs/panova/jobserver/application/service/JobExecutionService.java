/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionClearDTO;
import cn.zclabs.panova.jobserver.application.dto.execution.JobExecutionQueryDTO;
import cn.zclabs.panova.jobserver.application.exception.JobOutcomeUnknownException;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.application.port.JobExecutionControlPort;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobExecutionVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogGroupVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogScopeVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutionStatus;
import cn.zclabs.panova.jobserver.domain.enums.JobLogClearStrategy;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 查询执行记录、按行读取日志、终止任务，并分批清理历史记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Service
@RequiredArgsConstructor
public class JobExecutionService {

    /**
     * 执行记录仓储
     */
    private final JobExecutionRepository jobExecutionRepository;

    /**
     * 现存执行器分组
     */
    private final JobExecutorRepository jobExecutorRepository;

    /**
     * 历史和当前分组授权
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;

    /**
     * 读取执行器日志和发送任务终止命令
     */
    private final JobExecutionControlPort jobExecutionControlPort;

    /**
     * 读取当前操作者可查询的现存和历史分组；按 READ 规则合并现存执行器和历史记录的分组，
     * 删除分组不撤销历史查询入口
     *
     * @return {@link JobLogScopeVO} 执行记录查询范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobLogScopeVO getScope() {
        jobResourceAccessGuard.assertPlatform();
        Map<Integer, JobLogGroupVO> groups = new TreeMap<>();
        jobExecutorRepository.findLogScopeGroups(null).forEach(group -> groups.put(group.id(), group));
        jobExecutionRepository.findHistoricalGroupIds(null).forEach(id -> {
            if (id > 0) {
                groups.computeIfAbsent(id, key -> JobLogGroupVO.builder()
                    .id(key)
                    .name(ServerI18nUtils.getMessage("job.management.historical-group", key))
                    .build());
            }
        });
        return JobLogScopeVO.builder().allGroups(true).groups(List.copyOf(groups.values())).build();
    }

    /**
     * 分页查询执行记录，由 READ 规则限制实际可见范围
     *
     * @param query 分页筛选条件
     * @return {@link RPage} 执行记录页面
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public RPage<JobExecutionVO> page(JobExecutionQueryDTO query) {
        jobResourceAccessGuard.assertPlatform();
        return jobExecutionRepository.findPage(query);
    }

    /**
     * 按历史记录本身的分组读取详情
     *
     * @param id 执行记录 ID
     * @return {@link JobExecutionVO} 执行详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobExecutionVO get(long id) {
        jobResourceAccessGuard.assertPlatform();
        JobExecutionVO execution = jobExecutionRepository.findVOById(id);
        if (execution == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return execution;
    }

    /**
     * 从指定行读取目标执行器保存的任务日志
     *
     * @param id          执行记录 ID
     * @param fromLineNum 起始行
     * @return {@link JobLogTailVO} 本次读取内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobLogTailVO getTail(long id, int fromLineNum) {
        jobResourceAccessGuard.assertPlatform();
        if (fromLineNum < 1) {
            throw BizException.i18n("job.management.log-line-invalid");
        }
        JobExecution execution = jobResourceAccessGuard.requireExecution(id);
        return jobExecutionControlPort.readTail(execution, fromLineNum);
    }

    /**
     * 执行器确认终止成功后才更新执行记录，无法确认结果时抛出 {@link JobOutcomeUnknownException}
     *
     * @param id 执行记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void kill(long id) {
        jobResourceAccessGuard.assertPlatform();

        // 1. 校验历史记录与当前任务的分组权限，并确认任务仍在运行
        JobExecution execution = jobResourceAccessGuard.requireKillableExecution(id);
        if (!JobExecutionStatus.RUNNING.matches(execution.getTriggerCode(), execution.getHandleCode())) {
            throw BizException.i18n("job.management.kill-not-running");
        }

        // 2. 终止命令只发送一次，无法确认结果时向上抛出待确认异常
        jobExecutionControlPort.kill(execution, execution.getJobId());
    }

    /**
     * 按任务或执行器分组清理执行记录，单批最多一千条
     *
     * @param input 清理范围和清理策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    public void clear(JobExecutionClearDTO input) {
        jobResourceAccessGuard.assertPlatform();
        int group = input.jobGroup();
        int jobId = input.jobId();

        // 1. 将清理策略转换为时间或数量条件
        JobLogClearStrategy strategy;
        try {
            strategy = JobLogClearStrategy.fromNativeValue(input.type());
        } catch (IllegalArgumentException ex) {
            throw BizException.i18n("job.management.clear-type-invalid");
        }
        Date before = switch (strategy.getAgeUnit()) {
            case MONTHS -> JobDateUtils.addMonths(JobDateUtils.now(), -strategy.getAgeAmount());
            case YEARS -> JobDateUtils.addYears(JobDateUtils.now(), -strategy.getAgeAmount());
            case NONE -> null;
        };
        int keepCount = strategy.getKeepCount();

        // 2. 按 WRITE 范围分批删除；后续批次失败时，已删除的批次不会回滚
        List<Long> ids;
        do {
            ids = JobDataScopeHolder.callWithWriteRules(
                () -> jobExecutionRepository.findClearIds(group, jobId, before, keepCount));
            if (ObjectUtils.isNotEmpty(ids)) {
                if (jobExecutionRepository.removeAll(ids) == 0) {
                    throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
                }
            }
        } while (ObjectUtils.isNotEmpty(ids));
    }

    /**
     * 删除任务时清理关联执行记录，与任务删除使用同一事务
     *
     * @param jobId 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void removeByTaskId(int jobId) {
        jobExecutionRepository.removeByJobId(jobId);
    }
}
