/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.guard;

import com.google.common.primitives.Ints;
import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobScheduleCalculator;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.misfire.MisfireStrategyEnum;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouteStrategyEnum;
import com.xxl.job.core.constant.ExecutorBlockStrategyEnum;
import com.xxl.job.core.glue.GlueTypeEnum;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 保存任务前执行原生字段校验，并核对所有子任务的实际分组
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Component
@RequiredArgsConstructor
public class JobTaskWriteGuard {

    /**
     * 任务和分组的实际归属校验
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;
    /**
     * 原生调度类型与表达式校验
     */
    private final JobScheduleCalculator jobScheduleCalculator;

    /**
     * 按运行类型校验新任务，并规范化提交的 Shell 源码换行
     *
     * @param task 待创建任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void validateCreate(JobTask task) {
        // 1. 校验任务分组和通用配置，再按运行类型确定处理器要求
        jobResourceAccessGuard.requireGroup(task.getJobGroup());
        validateCommon(task, 0);

        GlueTypeEnum glue = GlueTypeEnum.match(task.getGlueType());
        if (glue == null) {
            throw BizException.i18n("job.management.glue-type-invalid");
        }
        if (glue == GlueTypeEnum.BEAN) {
            if (blank(task.getExecutorHandler())) {
                throw BizException.i18n("job.management.handler-required");
            }
            return;
        }

        // 2. 移除 Shell 源码中的回车字符，兼容 Windows 换行
        if (glue != GlueTypeEnum.GLUE_SHELL || task.getGlueSource() == null) {
            return;
        }

        task.setGlueSource(task.getGlueSource().replace(Chars.CARRIAGE_RETURN, Chars.EMPTY));
    }

    /**
     * 更新任务前校验目标分组和所有子任务，原分组由调用方先按数据库校验
     *
     * @param task 更新后的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void validateUpdate(JobTask task) {
        jobResourceAccessGuard.requireGroup(task.getJobGroup());
        validateCommon(task, task.getId());
        if (GlueTypeEnum.match(task.getGlueType()) == GlueTypeEnum.BEAN && blank(task.getExecutorHandler())) {
            throw BizException.i18n("job.management.handler-required");
        }
    }

    /**
     * 调度、路由、阻塞和子任务配置沿用原生判定
     *
     * @param task  待保存任务
     * @param ownId 更新时的自身任务 ID；新增时为零
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private void validateCommon(JobTask task, int ownId) {
        // 1. 基础字段与原生调度类型校验，拒绝错误表达式
        if (blank(task.getName()) || blank(task.getAuthor())) {
            throw BizException.i18n("job.management.task-required");
        }
        jobScheduleCalculator.validate(task.getScheduleType(), task.getScheduleConf());

        // 2. 路由、错过触发与阻塞策略须匹配引擎支持的枚举
        if (ExecutorRouteStrategyEnum.match(task.getExecutorRouteStrategy(), null) == null
            || MisfireStrategyEnum.match(task.getMisfireStrategy(), null) == null
            || ExecutorBlockStrategyEnum.match(task.getExecutorBlockStrategy(), null) == null) {
            throw BizException.i18n("job.management.strategy-invalid");
        }

        // 3. 子任务逐个检查真实分组，最后才规范化处理器名称
        task.setChildJobId(validateChildren(task.getChildJobId(), ownId));
        task.setExecutorHandler(StringUtils.trimToEmpty(task.getExecutorHandler()));
    }

    /**
     * 子任务逐个按数据库真实分组授权，并保持原有逗号分隔表示
     *
     * @param childJobIds 用户提交的子任务 ID 文本
     * @param ownId       更新时的自身任务 ID
     * @return {@link String} 校验后的原生子任务 ID 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private String validateChildren(String childJobIds, int ownId) {
        // 1. 未配置子任务时保持原值，其余按逗号拆分
        if (blank(childJobIds)) {
            return childJobIds;
        }
        String[] parts = childJobIds.split(Chars.COMMA, -1);
        List<String> normalized = new ArrayList<>(parts.length);

        for (String part : parts) {
            // 2. 校验任务 ID 的格式和范围，并禁止把自身设为子任务
            if (!part.matches("[0-9]+")) {
                throw BizException.i18n("job.management.child-invalid", part);
            }
            Integer childId = Ints.tryParse(part);
            if (childId == null || childId == ownId && ownId > 0) {
                throw BizException.i18n("job.management.child-invalid", part);
            }

            // 3. 按子任务实际所属分组检查写权限，权限不足时保留原异常
            try {
                jobResourceAccessGuard.requireWritableTask(childId);
            } catch (BizException ex) {
                if (ex.getResultCode() == ResultCode.API_PERMISSION_DENIED
                    || ex.getResultCode() == ResultCode.DATA_SCOPE_RUNTIME_DENIED) {
                    throw ex;
                }
                throw BizException.i18n("job.management.child-invalid", part);
            }
            normalized.add(part);
        }
        return String.join(Chars.COMMA, normalized);
    }

    /**
     * 沿用原生非空判断，空字符串或纯空白都无效
     *
     * @param value 待校验文本
     * @return {@code boolean} 是否为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static boolean blank(String value) {
        return StringUtils.isBlank(value);
    }
}
