/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.protocol;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.application.assembler.JobTaskCommandAssembler;
import cn.zclabs.panova.jobserver.application.service.JobTaskService;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import com.xxl.job.core.openapi.admin.dto.JobAddRequest;
import com.xxl.job.core.openapi.admin.dto.JobOperateRequest;
import com.xxl.job.core.openapi.admin.dto.JobTriggerRequest;
import com.xxl.job.core.openapi.admin.dto.JobUpdateRequest;
import com.xxl.tool.concurrent.TokenBucket;
import com.xxl.tool.response.Response;
import com.xxl.tool.response.ResponseCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 对应官方 AdminJobBiz 的任务 OpenAPI，委托任务服务完成校验、保存和审计
 * 调用方只能新增或操作自身分组内的任务；OpenAPI 更新保留任务原有分组和子任务
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Service
@RequiredArgsConstructor
public class JobAdminJobBizImpl {

    /**
     * OpenAPI 请求在系统上下文中执行时使用的任务名，写入操作审计
     */
    private static final String OPENAPI_JOB_NAME = "xxl-job-openapi";

    /**
     * 令牌桶每秒发放的许可数，沿用原生限流配置
     */
    private static final int PERMITS_PER_SECOND = 100;

    /**
     * 令牌桶预热时长，沿用原生限流配置
     */
    private static final Duration WARMUP_PERIOD = Duration.ofSeconds(30);

    /**
     * 单次请求等待许可的最长时间
     */
    private static final Duration ACQUIRE_TIMEOUT = Duration.ofMillis(1000L);

    /**
     * 任务配置用例
     */
    private final JobTaskService jobTaskService;

    /**
     * 任务参数转换，把 OpenAPI 请求转成保存和触发参数
     */
    private final JobTaskCommandAssembler jobTaskCommandAssembler;

    /**
     * 所有任务 OpenAPI 共用的限流令牌桶
     */
    private final TokenBucket tokenBucket = TokenBucket.create(PERMITS_PER_SECOND, WARMUP_PERIOD);

    /**
     * 新增任务，目标分组必须是调用方分组
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方新增任务请求
     * @return {@link Response} 成功时 data 为新任务 ID
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> addJob(JobExecutorDO executor, JobAddRequest request) {
        return invoke(() -> jobTaskService.createByExecutor(executor.getId(), jobTaskCommandAssembler.toSaveDTO(request)));
    }

    /**
     * 更新调用方分组内的任务配置，分组和子任务保持原值
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方更新任务请求
     * @return {@link Response} 更新结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> updateJob(JobExecutorDO executor, JobUpdateRequest request) {
        return invoke(() -> {
            jobTaskService.updateByExecutor(executor.getId(), request.getId(),
                jobTaskCommandAssembler.toSaveDTO(request, executor.getId()));
            return null;
        });
    }

    /**
     * 删除调用方分组内的任务，任务不存在时按原生幂等语义返回成功
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方任务操作请求
     * @return {@link Response} 删除结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> removeJob(JobExecutorDO executor, JobOperateRequest request) {
        return invoke(() -> {
            jobTaskService.removeByExecutor(executor.getId(), request.getId());
            return null;
        });
    }

    /**
     * 启用调用方分组内任务的调度
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方任务操作请求
     * @return {@link Response} 启用结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> startJob(JobExecutorDO executor, JobOperateRequest request) {
        return invoke(() -> {
            jobTaskService.startByExecutor(executor.getId(), request.getId());
            return null;
        });
    }

    /**
     * 停止调用方分组内任务的调度
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方任务操作请求
     * @return {@link Response} 停止结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> stopJob(JobExecutorDO executor, JobOperateRequest request) {
        return invoke(() -> {
            jobTaskService.stopByExecutor(executor.getId(), request.getId());
            return null;
        });
    }

    /**
     * 手动触发调用方分组内的任务，成功只代表已提交触发；指定分组外地址时，要求本次认证的令牌仍是分组当前令牌
     *
     * @param executor 已通过令牌校验的调用方分组
     * @param request  官方触发请求
     * @return {@link Response} 触发受理结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> triggerJob(JobExecutorDO executor, JobTriggerRequest request) {
        return invoke(() -> {
            jobTaskService.triggerByExecutor(executor.getId(), ServerUtils.sha256Hex(executor.getAccessToken()), request.getId(),
                jobTaskCommandAssembler.toTriggerDTO(request));
            return null;
        });
    }

    /**
     * 限流后在系统上下文中执行任务操作，业务校验失败按原生 Response 返回本地化提示
     *
     * @param action 任务操作，返回值作为成功响应的 data
     * @return {@link Response} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private Response<String> invoke(Supplier<String> action) {
        if (!tokenBucket.tryAcquire(1, ACQUIRE_TIMEOUT)) {
            return Response.of(ResponseCode.CODE_502.getCode(), "Too many requests, please try again later.");
        }
        try {
            return Response.ofSuccess(JobDataScopeHolder.callUnscoped(action));
        } catch (BizException ex) {
            return Response.ofFail(ServerI18nUtils.getMessage(ex));
        }
    }

}
