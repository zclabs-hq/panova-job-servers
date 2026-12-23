/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.guard;

import com.google.common.base.Splitter;
import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

/**
 * 检查调用方数据范围上下文、资源可访问性和跨资源业务约束，数据范围由 {@code JobDataScopeInnerInterceptor} 计算
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Component
@RequiredArgsConstructor
public class JobResourceAccessGuard {

    /**
     * 使用分组外地址触发任务所需的执行器编辑权限
     */
    public static final String EXECUTOR_UPDATE_PERMISSION = "job:executor:update";

    private final JobExecutionRepository jobExecutionRepository;
    private final JobExecutorRepository jobExecutorRepository;
    private final JobTaskRepository jobTaskRepository;

    /**
     * 管理入口必须具备由主应用透传的数据范围上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void assertPlatform() {
        if (!JobDataScopeHolder.isScoped()) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
    }

    /**
     * 检查任务引用的执行器在 READ 范围内且实际存在
     *
     * @param groupId 执行器 ID
     * @return {@link JobExecutor} 可读取的执行器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobExecutor requireGroup(int groupId) {
        JobExecutor group = jobExecutorRepository.findById(groupId);
        if (group == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return group;
    }

    /**
     * 校验手动触发地址；分组外地址另需执行器编辑权限及分组写范围，避免泄露令牌和 GLUE 源码
     *
     * @param task        已按写范围读取的任务
     * @param addressList 本次指定的执行器地址，逗号分隔，为空表示使用分组地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void checkTriggerAddress(JobTask task, String addressList) {
        if (StringUtils.isBlank(addressList)) {
            return;
        }
        JobExecutor group = JobDataScopeHolder.callUnscoped(() -> jobExecutorRepository.findById(task.getJobGroup()));
        if (registered(group, addressList)) {
            return;
        }
        if (!JobDataScopeHolder.canUseExternalTriggerAddress()) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "job.management.trigger-address-denied");
        }
        requireWritableGroup(task.getJobGroup());
    }

    /**
     * 校验 OpenAPI 指定的执行器地址，分组外地址要求认证令牌与分组当前令牌一致
     * 避免认证缓存尚未刷新时，将新令牌发往旧令牌持有者指定的地址
     *
     * @param executorGroupId        已通过令牌校验的调用方分组 ID
     * @param authenticatedTokenHash 本次请求认证通过的分组令牌摘要
     * @param addressList            本次指定的执行器地址，逗号分隔，为空表示使用分组地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void checkExecutorTriggerAddress(int executorGroupId, String authenticatedTokenHash, String addressList) {
        if (StringUtils.isBlank(addressList)) {
            return;
        }
        JobExecutor group = JobDataScopeHolder.callUnscoped(() -> jobExecutorRepository.findById(executorGroupId));
        if (registered(group, addressList)) {
            return;
        }
        if (group == null || !Objects.equals(authenticatedTokenHash, ServerUtils.sha256Hex(group.getAccessToken()))) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
    }

    /**
     * 判断指定地址是否都登记在分组的地址列表中
     *
     * @param group       执行器分组，不存在时为 null
     * @param addressList 逗号分隔的地址
     * @return {@code boolean} 都已登记时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static boolean registered(JobExecutor group, String addressList) {
        Set<String> trusted = group == null ? Set.of() : splitAddresses(group.getAddressList());
        return trusted.containsAll(splitAddresses(addressList));
    }

    /**
     * 拆分逗号分隔的地址并去掉空白
     *
     * @param addressList 逗号分隔的地址
     * @return {@link Set} 非空地址集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static Set<String> splitAddresses(String addressList) {
        if (StringUtils.isBlank(addressList)) {
            return Set.of();
        }
        return Set.copyOf(Splitter.on(Chars.COMMA).trimResults().omitEmptyStrings().splitToList(addressList));
    }

    /**
     * 按 WRITE 范围检查执行器，也用于事务内校验新增或修改后的配置
     *
     * @param groupId 执行器 ID
     * @return {@link JobExecutor} 可写入的执行器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobExecutor requireWritableGroup(int groupId) {
        JobExecutor group = JobDataScopeHolder.callWithWriteRules(() -> jobExecutorRepository.findById(groupId));
        if (group == null) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        return group;
    }

    /**
     * 读取 READ 范围内的任务，源码历史沿用所属任务的范围
     *
     * @param id 任务 ID
     * @return {@link JobTask} 可读取的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobTask requireTask(int id) {
        JobTask task = jobTaskRepository.findById(id);
        if (task == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return task;
    }

    /**
     * 检查任务 WRITE 范围，供修改、触发和子任务引用使用
     *
     * @param id 任务 ID
     * @return {@link JobTask} 可操作的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobTask requireWritableTask(int id) {
        JobTask task = JobDataScopeHolder.callWithWriteRules(() -> jobTaskRepository.findById(id));
        if (task == null) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        return task;
    }

    /**
     * 历史记录按自身字段应用 READ 范围，任务迁组或删除不改变历史归属
     *
     * @param id 执行记录 ID
     * @return {@link JobExecution} 可读取的执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobExecution requireExecution(long id) {
        JobExecution execution = jobExecutionRepository.findById(id);
        if (execution == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return execution;
    }

    /**
     * 终止需要记录和当前任务的 WRITE 权限，并确认任务没有迁组
     *
     * @param id 执行记录 ID
     * @return {@link JobExecution} 可终止的执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobExecution requireKillableExecution(long id) {
        JobExecution execution = JobDataScopeHolder.callWithWriteRules(() -> jobExecutionRepository.findById(id));
        if (execution == null) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        JobTask task = requireWritableTask(execution.getJobId());
        if (task.getJobGroup() != execution.getJobGroup()) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
        return execution;
    }

    /**
     * 检查全量引用和最后一个执行器，避免隐藏数据导致错误删除
     *
     * @param groupId 已通过 WRITE 检查的执行器 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void assertGroupDeletionAllowed(int groupId) {
        if (JobDataScopeHolder.callUnscoped(() -> jobTaskRepository.countByGroup(groupId)) > 0) {
            throw BizException.i18n("job.management.group-has-tasks");
        }
        if (JobDataScopeHolder.callUnscoped(jobExecutorRepository::countAll) == 1) {
            throw BizException.i18n("job.management.last-group");
        }
    }
}
