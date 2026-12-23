/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.protocol;

import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import com.xxl.job.core.openapi.admin.dto.CallbackData;
import com.xxl.job.core.openapi.admin.dto.CallbackRequest;
import com.xxl.job.core.openapi.admin.dto.RegistryRequest;
import com.xxl.tool.core.StringTool;
import com.xxl.tool.response.Response;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Objects;

/**
 * 对应官方 AdminBiz 的回调与注册处理
 * 方法额外接收已通过令牌校验的调用方分组，回调和注册只作用于该分组，不再实现官方接口
 *
 * @author xuxueli 2017-07-27 21:54:20
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Service
public class JobAdminBizImpl {

    /**
     * 协议请求在系统上下文中执行时使用的任务名
     */
    private static final String PROTOCOL_JOB_NAME = "xxl-job-protocol";

    /**
     * 按请求头中的应用名和令牌识别调用方分组，令牌按常量时间比较
     *
     * @param appName     请求头中的执行器应用名
     * @param accessToken 请求头中的通信令牌
     * @return {@link JobExecutorDO} 校验通过的分组；应用名不存在或令牌不一致时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobExecutorDO authenticate(String appName, String accessToken) {
        if (StringTool.isBlank(appName) || StringTool.isBlank(accessToken)) {
            return null;
        }
        JobExecutorDO group = JobSchedulerLifecycle.getInstance().getJobRegistryManager().loadByAppName(appName);
        if (group == null || StringTool.isBlank(group.getAccessToken())) {
            return null;
        }
        boolean matched = MessageDigest.isEqual(group.getAccessToken().getBytes(StandardCharsets.UTF_8),
            accessToken.getBytes(StandardCharsets.UTF_8));
        return matched ? group : null;
    }

    /**
     * 接收执行结果回调，只处理属于调用方分组的执行记录
     *
     * @param executor        已通过令牌校验的调用方分组
     * @param callbackRequest 官方回调请求
     * @return {@link Response} 回调受理结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public Response<String> callback(JobExecutorDO executor, CallbackRequest callbackRequest) {
        List<CallbackData> callbackList = callbackRequest == null ? null : callbackRequest.getCallbackList();
        if (callbackList == null) {
            return Response.ofFail("Illegal Argument.");
        }
        return JobDataScopeHolder.callUnscoped(
            () -> JobSchedulerLifecycle.getInstance().getJobCompletionManager().callback(executor.getId(), callbackList));
    }

    /**
     * 接收执行器注册，注册键必须是调用方自身的应用名
     *
     * @param executor        已通过令牌校验的调用方分组
     * @param registryRequest 官方注册请求
     * @return {@link Response} 注册受理结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public Response<String> registry(JobExecutorDO executor, RegistryRequest registryRequest) {
        if (!ownsRegistryKey(executor, registryRequest)) {
            return Response.ofFail("invalid request, registryKey not match appname.");
        }
        return JobDataScopeHolder.callUnscoped(
            () -> JobSchedulerLifecycle.getInstance().getJobRegistryManager().registry(registryRequest));
    }

    /**
     * 接收执行器注销，注册键必须是调用方自身的应用名
     *
     * @param executor        已通过令牌校验的调用方分组
     * @param registryRequest 官方注销请求
     * @return {@link Response} 注销受理结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public Response<String> registryRemove(JobExecutorDO executor, RegistryRequest registryRequest) {
        if (!ownsRegistryKey(executor, registryRequest)) {
            return Response.ofFail("invalid request, registryKey not match appname.");
        }
        return JobDataScopeHolder.callUnscoped(
            () -> JobSchedulerLifecycle.getInstance().getJobRegistryManager().registryRemove(registryRequest));
    }

    /**
     * 防止持有某个分组令牌的执行器替其他应用注册或注销地址
     *
     * @param executor        已通过令牌校验的调用方分组
     * @param registryRequest 注册或注销请求
     * @return {@code boolean} 注册键是否为调用方应用名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static boolean ownsRegistryKey(JobExecutorDO executor, RegistryRequest registryRequest) {
        return registryRequest != null && Objects.equals(executor.getAppName(), registryRequest.getRegistryKey());
    }

}
