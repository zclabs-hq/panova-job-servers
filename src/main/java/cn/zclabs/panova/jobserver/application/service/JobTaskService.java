/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.JobVersionChecks;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import cn.zclabs.panova.jobserver.application.assembler.JobTaskCommandAssembler;
import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskSaveDTO;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskTriggerDTO;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.application.guard.JobTaskWriteGuard;
import cn.zclabs.panova.jobserver.application.port.JobDispatchPort;
import cn.zclabs.panova.jobserver.controller.vo.task.JobTaskVO;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobScheduleCalculator;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobScheduleManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerStatus;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.ScheduleTypeEnum;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 任务配置、启停与手动触发，沿用原调度器的状态和预读时间规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Service
@RequiredArgsConstructor
public class JobTaskService {

    /**
     * 任务配置仓储
     */
    private final JobTaskRepository jobTaskRepository;

    /**
     * 按数据库实际归属检查资源
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;

    /**
     * 任务字段与子任务引用校验
     */
    private final JobTaskWriteGuard jobTaskWriteGuard;

    /**
     * 请求参数转任务领域实体
     */
    private final JobTaskCommandAssembler jobTaskCommandAssembler;

    /**
     * 计算任务的下次调度时间
     */
    private final JobScheduleCalculator jobScheduleCalculator;

    /**
     * 手动触发调度线程池
     */
    private final JobDispatchPort jobDispatchPort;

    /**
     * 任务代码历史服务
     */
    private final JobCodeService jobCodeService;

    /**
     * 任务关联执行记录服务
     */
    private final JobExecutionService jobExecutionService;

    /**
     * 按实际授权分组分页读取任务
     *
     * @param query 查询筛选条件
     * @return {@link RPage} 任务页面
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public RPage<JobTaskVO> page(JobTaskQueryDTO query) {
        jobResourceAccessGuard.assertPlatform();
        return jobTaskRepository.findPage(query);
    }

    /**
     * 读取授权任务的普通详情，代码正文单独鉴权
     *
     * @param id 任务 ID
     * @return {@link JobTaskVO} 任务详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobTaskVO get(int id) {
        jobResourceAccessGuard.assertPlatform();
        JobTaskVO task = jobTaskRepository.findVOById(id);
        if (task == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return task;
    }

    /**
     * 预览最多五次触发时间
     *
     * @param scheduleType 调度类型
     * @param scheduleConf 调度配置
     * @return {@link List} 日期文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public List<String> listNextTimes(String scheduleType, String scheduleConf) {
        jobResourceAccessGuard.assertPlatform();
        return jobScheduleCalculator.preview(scheduleType, scheduleConf);
    }

    /**
     * 校验分组、策略和子任务后新增任务
     *
     * @param input 新任务参数
     * @return {@link String} 生成的任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public String create(JobTaskSaveDTO input) {
        jobResourceAccessGuard.assertPlatform();
        return createTask(input);
    }

    /**
     * 执行器 OpenAPI 新增任务，目标分组必须是调用方自身所在分组
     *
     * @param executorGroupId 已通过令牌校验的调用方分组 ID
     * @param input           新任务参数
     * @return {@link String} 生成的任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public String createByExecutor(int executorGroupId, JobTaskSaveDTO input) {
        if (input.jobGroup() == null || input.jobGroup() != executorGroupId) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
        return createTask(input);
    }

    /**
     * 新增任务的公共流程，调用方已确认操作者身份
     *
     * @param input 新任务参数
     * @return {@link String} 生成的任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private String createTask(JobTaskSaveDTO input) {
        // 1. 按可信操作者校验目标分组、调度策略和子任务归属
        JobTask task = jobTaskCommandAssembler.toTask(input);
        jobTaskWriteGuard.validateCreate(task);

        // 2. 沿用 XXL-JOB 的创建时间和自增任务 ID，在同一事务内记录结果
        Date now = JobDateUtils.now();
        task.setAddTime(now);
        task.setUpdateTime(now);
        task.setGlueUpdatetime(now);
        int id = jobTaskRepository.save(task);
        if (id < 1) {
            throw BizException.i18n("job.management.save-failed");
        }
        // 写入仍在当前事务内，目标分组不满足 WRITE 规则时整笔回滚
        jobResourceAccessGuard.requireWritableTask(id);
        return Integer.toString(id);
    }

    /**
     * 同时校验原分组和目标分组；仅改变 XXL-JOB 允许更新的配置字段
     *
     * @param id    任务 ID
     * @param input 更新参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(int id, JobTaskSaveDTO input) {
        jobResourceAccessGuard.assertPlatform();
        int expectedVersion = JobVersionChecks.requireVersion(input.version());
        updateTask(id, input, null, expectedVersion);
    }

    /**
     * 执行器 OpenAPI 更新任务，只能修改调用方分组内的任务，分组和子任务保持原值
     *
     * @param executorGroupId 已通过令牌校验的调用方分组 ID
     * @param id              任务 ID
     * @param input           更新参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateByExecutor(int executorGroupId, int id, JobTaskSaveDTO input) {
        updateTask(id, input, executorGroupId, null);
    }

    /**
     * 更新任务的公共流程，调用方已确认操作者身份
     *
     * @param id              任务 ID
     * @param input           更新参数
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @param expectedVersion 管理端提交的预期版本号，OpenAPI 调用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void updateTask(int id, JobTaskSaveDTO input, Integer executorGroupId, Integer expectedVersion) {
        // 1. 按数据库中的原分组校验权限和版本号
        JobTask task = requireTaskForOperator(id, executorGroupId);
        if (expectedVersion != null) {
            JobVersionChecks.assertMatches(task.getVersion(), expectedVersion.intValue());
        }
        String previousType = task.getScheduleType();
        String previousConf = task.getScheduleConf();
        int previousGroup = task.getJobGroup();
        String previousChildren = task.getChildJobId();
        jobTaskCommandAssembler.update(input, task);
        // OpenAPI 请求不含分组与子任务字段，保留原配置，避免迁出分组或清空子任务
        if (executorGroupId != null) {
            task.setJobGroup(previousGroup);
            task.setChildJobId(previousChildren);
        }
        task.setExecutorTimeout(Objects.requireNonNullElse(input.executorTimeout(), 0));
        task.setExecutorFailRetryCount(Objects.requireNonNullElse(input.executorFailRetryCount(), 0));

        // 2. 再校验目标分组与子任务，防止变更分组或引用子任务时越权
        jobTaskWriteGuard.validateUpdate(task);

        // 3. 运行中的任务在调度配置变化时重算下次触发时间，并递增调度版本
        boolean reschedule = task.getTriggerStatus() == TriggerStatus.RUNNING.getValue()
            && (!Objects.equals(previousType, task.getScheduleType())
            || !Objects.equals(previousConf, task.getScheduleConf()));
        if (reschedule) {
            Date next = jobScheduleCalculator.next(task, afterPreRead());
            if (next == null) {
                throw BizException.i18n("job.management.schedule-invalid");
            }
            task.setTriggerNextTime(next.getTime());
        }

        // 4. 按版本号更新配置，未命中时抛出并发冲突
        task.setUpdateTime(JobDateUtils.now());
        JobVersionChecks.assertUpdated(jobTaskRepository.updateConfiguration(task, reschedule));
        // 同时检查修改后的分组，防止从授权范围内迁出
        jobResourceAccessGuard.requireWritableTask(id);
    }

    /**
     * 删除任务、可写的关联执行记录及代码历史；范围内无此任务时直接返回
     *
     * @param id    任务 ID
     * @param input 版本号参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void remove(int id, JobVersionDTO input) {
        jobResourceAccessGuard.assertPlatform();
        int expectedVersion = JobVersionChecks.requireVersion(input.version());
        removeTask(id, null, expectedVersion);
    }

    /**
     * 执行器 OpenAPI 删除任务，只能删除调用方分组内的任务
     *
     * @param executorGroupId 已通过令牌校验的调用方分组 ID
     * @param id              任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void removeByExecutor(int executorGroupId, int id) {
        removeTask(id, executorGroupId, null);
    }

    /**
     * 删除任务的公共流程，调用方已确认操作者身份
     *
     * @param id              任务 ID
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @param expectedVersion 管理端提交的预期版本号，OpenAPI 调用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void removeTask(int id, Integer executorGroupId, Integer expectedVersion) {
        // 1. 记录不存在时直接返回，存在时校验分组权限和版本号
        JobTask task = JobDataScopeHolder.callWithWriteRules(() -> jobTaskRepository.findById(id));
        if (task == null) {
            return;
        }
        assertExecutorOwns(task, executorGroupId);
        int deleteVersion;
        if (expectedVersion != null) {
            deleteVersion = JobVersionChecks.assertMatches(task.getVersion(), expectedVersion.intValue());
        } else {
            deleteVersion = JobVersionChecks.requireVersion(task.getVersion());
        }

        // 2. 按版本号删除任务，成功后再清理执行记录和代码历史
        JobVersionChecks.assertUpdated(jobTaskRepository.remove(id, deleteVersion));
        jobExecutionService.removeByTaskId(id);
        jobCodeService.removeByTaskId(id);
    }

    /**
     * 计算预读窗口后的首次触发时间并启用调度
     *
     * @param id 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void start(int id) {
        jobResourceAccessGuard.assertPlatform();
        startTask(id, null);
    }

    /**
     * 执行器 OpenAPI 启用调度，只能操作调用方分组内的任务
     *
     * @param executorGroupId 已通过令牌校验的调用方分组 ID
     * @param id              任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void startByExecutor(int executorGroupId, int id) {
        startTask(id, executorGroupId);
    }

    /**
     * 启用调度的公共流程，调用方已确认操作者身份
     *
     * @param id              任务 ID
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void startTask(int id, Integer executorGroupId) {
        // 1. 校验分组权限；NONE 类型不能启用，已启用时直接返回
        JobTask task = requireTaskForOperator(id, executorGroupId);
        if (ScheduleTypeEnum.match(task.getScheduleType(), ScheduleTypeEnum.NONE) == ScheduleTypeEnum.NONE) {
            throw BizException.i18n("job.management.start-none");
        }
        if (task.getTriggerStatus() == TriggerStatus.RUNNING.getValue()) {
            return;
        }

        // 2. 避开调度器当前预读窗口，沿用 XXL-JOB 的下次触发时间计算规则
        Date next = jobScheduleCalculator.next(task, afterPreRead());
        if (next == null) {
            throw BizException.i18n("job.management.schedule-invalid");
        }

        // 3. 按原状态和版本号更新为运行态，并递增版本号与调度版本
        task.setTriggerStatus(TriggerStatus.RUNNING.getValue());
        task.setTriggerLastTime(0);
        task.setTriggerNextTime(next.getTime());
        task.setUpdateTime(JobDateUtils.now());
        JobVersionChecks.assertUpdated(jobTaskRepository.updateTriggerState(task, TriggerStatus.STOPPED.getValue()));
    }

    /**
     * 停止未来调度，不终止已运行的任务
     *
     * @param id 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void stop(int id) {
        jobResourceAccessGuard.assertPlatform();
        stopTask(id, null);
    }

    /**
     * 执行器 OpenAPI 停止调度，只能操作调用方分组内的任务
     *
     * @param executorGroupId 已通过令牌校验的调用方分组 ID
     * @param id              任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void stopByExecutor(int executorGroupId, int id) {
        stopTask(id, executorGroupId);
    }

    /**
     * 停止调度的公共流程，调用方已确认操作者身份
     *
     * @param id              任务 ID
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void stopTask(int id, Integer executorGroupId) {
        // 1. 校验分组权限，已停用时直接返回，不向执行器发送终止命令
        JobTask task = requireTaskForOperator(id, executorGroupId);
        if (task.getTriggerStatus() == TriggerStatus.STOPPED.getValue()) {
            return;
        }

        // 2. 按原状态和版本号停止调度、清零触发时间，并递增版本号与调度版本
        task.setTriggerStatus(TriggerStatus.STOPPED.getValue());
        task.setTriggerLastTime(0);
        task.setTriggerNextTime(0);
        task.setUpdateTime(JobDateUtils.now());
        JobVersionChecks.assertUpdated(jobTaskRepository.updateTriggerState(task, TriggerStatus.RUNNING.getValue()));
    }

    /**
     * 向调度线程池提交一次触发请求，成功只代表请求已入队
     *
     * @param id    任务 ID
     * @param input 本次执行参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void trigger(int id, JobTaskTriggerDTO input) {
        jobResourceAccessGuard.assertPlatform();
        JobTask task = jobResourceAccessGuard.requireWritableTask(id);
        jobResourceAccessGuard.checkTriggerAddress(task, input.addressList());
        requireAccepted(jobDispatchPort.trigger(id, input.executorParam(), input.addressList()));
    }

    /**
     * 执行器 OpenAPI 手动触发，只能触发调用方分组内的任务；未传参数时按 XXL-JOB 的规则使用空参数
     *
     * @param executorGroupId        已通过令牌校验的调用方分组 ID
     * @param authenticatedTokenHash 本次请求认证通过的分组令牌摘要，指定分组外地址时与分组当前令牌比对
     * @param id                     任务 ID
     * @param input                  本次执行参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void triggerByExecutor(int executorGroupId, String authenticatedTokenHash, int id, JobTaskTriggerDTO input) {
        requireTaskForOperator(id, executorGroupId);
        jobResourceAccessGuard.checkExecutorTriggerAddress(executorGroupId, authenticatedTokenHash, input.addressList());
        String executorParam = StringUtils.defaultString(input.executorParam());
        requireAccepted(jobDispatchPort.trigger(id, executorParam, input.addressList()));
    }

    /**
     * 触发线程池已满时请求没有进入队列，提示稍后重试，不写成功审计
     *
     * @param accepted 请求是否进入触发线程池
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static void requireAccepted(boolean accepted) {
        if (!accepted) {
            throw BizException.i18n("job.management.trigger-busy");
        }
    }

    /**
     * 按 WRITE 范围读取任务；OpenAPI 调用时再确认任务属于调用方分组
     *
     * @param id              任务 ID
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @return {@link JobTask} 可操作的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private JobTask requireTaskForOperator(int id, Integer executorGroupId) {
        JobTask task = jobResourceAccessGuard.requireWritableTask(id);
        assertExecutorOwns(task, executorGroupId);
        return task;
    }

    /**
     * OpenAPI 调用方只能操作自身分组的任务，管理端调用不做此限制
     *
     * @param task            目标任务
     * @param executorGroupId OpenAPI 调用方分组 ID，管理端调用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static void assertExecutorOwns(JobTask task, Integer executorGroupId) {
        if (executorGroupId != null && task.getJobGroup() != executorGroupId) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
    }

    /**
     * 避开调度器当前预读周期
     *
     * @return {@link Date} 五秒后的起算时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static Date afterPreRead() {
        return new Date(System.currentTimeMillis() + JobScheduleManager.PRE_READ_MS);
    }
}
