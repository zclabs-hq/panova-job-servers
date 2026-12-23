/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.protocol;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import com.xxl.job.core.constant.Const;
import com.xxl.job.core.openapi.admin.dto.*;
import com.xxl.tool.core.StringTool;
import com.xxl.tool.json.GsonTool;
import com.xxl.tool.response.Response;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 官方 Executor 的 Admin 协议入口，只变更路径前缀，不包装原生请求或响应
 * 每个请求按应用名和该分组的通信令牌鉴权，后续动作只作用于调用方分组
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@RestController
@RequiredArgsConstructor
public class JobProtocolController {

    /**
     * 原生回调与注册处理，同时负责识别调用方分组
     */
    private final JobAdminBizImpl jobAdminBizImpl;

    /**
     * 任务 OpenAPI 处理
     */
    private final JobAdminJobBizImpl jobAdminJobBizImpl;

    /**
     * 按原生协议校验方法、请求体、应用名和令牌后派发固定动作
     *
     * @param request     HTTP 请求，用于校验方法
     * @param uri         原生动作名
     * @param accessToken 官方通信令牌请求头
     * @param appName     官方执行器应用名请求头
     * @param requestBody Executor 发送的原始 JSON 正文
     * @return {@link Response} 原生协议结果
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @RequestMapping("/job-admin/api/{uri}")
    public Response<?> api(HttpServletRequest request,
                           @PathVariable("uri") String uri,
                           @RequestHeader(value = Const.XXL_JOB_ACCESS_TOKEN, required = false) String accessToken,
                           @RequestHeader(value = Const.XXL_JOB_APPNAME, required = false) String appName,
                           @RequestBody(required = false) String requestBody) {
        // 1. 保留原生请求校验顺序和错误响应
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return Response.ofFail("invalid request, HttpMethod not support.");
        }
        if (StringTool.isBlank(uri)) {
            return Response.ofFail("invalid request, uri-mapping empty.");
        }
        if (StringTool.isBlank(requestBody)) {
            return Response.ofFail("invalid request, requestBody empty.");
        }
        if (StringTool.isBlank(accessToken) || StringTool.isBlank(appName)) {
            return Response.ofFail("invalid request, accessToken or appname is empty.");
        }

        // 2. 按应用名读取分组并比对令牌，应用名不存在与令牌错误返回同一提示
        JobExecutorDO executor = jobAdminBizImpl.authenticate(appName, accessToken);
        if (executor == null) {
            return Response.ofFail("invalid request, accessToken or appname invalid.");
        }

        // 3. 原样解析官方请求并派发，失败仍返回原生 Response
        try {
            return switch (uri) {
                case "callback" ->
                    jobAdminBizImpl.callback(executor, GsonTool.fromJson(requestBody, CallbackRequest.class));
                case "registry" ->
                    jobAdminBizImpl.registry(executor, GsonTool.fromJson(requestBody, RegistryRequest.class));
                case "registryRemove" ->
                    jobAdminBizImpl.registryRemove(executor, GsonTool.fromJson(requestBody, RegistryRequest.class));
                case "addJob" ->
                    jobAdminJobBizImpl.addJob(executor, GsonTool.fromJson(requestBody, JobAddRequest.class));
                case "updateJob" ->
                    jobAdminJobBizImpl.updateJob(executor, GsonTool.fromJson(requestBody, JobUpdateRequest.class));
                case "removeJob" ->
                    jobAdminJobBizImpl.removeJob(executor, GsonTool.fromJson(requestBody, JobOperateRequest.class));
                case "startJob" ->
                    jobAdminJobBizImpl.startJob(executor, GsonTool.fromJson(requestBody, JobOperateRequest.class));
                case "stopJob" ->
                    jobAdminJobBizImpl.stopJob(executor, GsonTool.fromJson(requestBody, JobOperateRequest.class));
                case "triggerJob" ->
                    jobAdminJobBizImpl.triggerJob(executor, GsonTool.fromJson(requestBody, JobTriggerRequest.class));
                default -> Response.ofFail("invalid request, uri-mapping(%s) not found.".formatted(uri));
            };
        } catch (Exception ex) {
            return Response.ofFail("openapi invoke error: %s".formatted(ex.getMessage()));
        }
    }

    /**
     * 按原生 Admin 协议直接返回 HTTP 200 和 JSON 错误，避免再次触发内容协商
     *
     * @param exception MVC 参数绑定或转换异常
     * @param response  当前 HTTP 响应
     * @throws IOException 向已断开的客户端写入失败
     * @author xuxueli
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler(Exception.class)
    public void handleProtocolException(Exception exception, HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write(GsonTool.toJson(Response.ofFail(exception.toString())));
    }
}
