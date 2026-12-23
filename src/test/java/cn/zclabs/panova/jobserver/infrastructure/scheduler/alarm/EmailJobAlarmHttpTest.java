/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm;

import cn.zclabs.panova.jobserver.common.core.R;
import cn.zclabs.panova.jobserver.common.util.ServerUtils;
import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm.EmailJobAlarm.AlarmDispatchPayload;
import cn.zclabs.panova.jobserver.infrastructure.security.InternalTokenInterceptor;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 基于本地 HTTP Server 验证失败告警跨进程投递与鉴权头封装
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-26
 */
class EmailJobAlarmHttpTest {

    /**
     * 本地桩 HTTP 服务
     */
    private HttpServer server;

    /**
     * 告警回调完整地址
     */
    private String alarmUrl;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        alarmUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/internal/job-bridge/alarm";
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void postsDeduplicatedAlarmWithInternalTokenAndReturnsTrueOnSuccess() {
        AtomicReference<String> receivedToken = new AtomicReference<>();
        AtomicReference<AlarmDispatchPayload> receivedPayload = new AtomicReference<>();
        server.createContext("/internal/job-bridge/alarm", exchange -> {
            receivedToken.set(exchange.getRequestHeaders().getFirst(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER));
            String rawBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedPayload.set(ServerUtils.fromJson(rawBody, AlarmDispatchPayload.class));
            byte[] resp = ServerUtils.toJson(R.ok()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });

        JobServerProperties props = new JobServerProperties();
        props.setInternalToken("bridge-token-123");
        props.getBridge().setAlarmUrl(alarmUrl);
        EmailJobAlarm alarm = new EmailJobAlarm(props);

        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        JobExecutorMapper mapper = mock(JobExecutorMapper.class);
        JobExecutorDO executor = new JobExecutorDO();
        executor.setId(3);
        executor.setName("默认执行器");
        when(mapper.selectById(3)).thenReturn(executor);
        when(lifecycle.getJobExecutorMapper()).thenReturn(mapper);

        try (MockedStatic<JobSchedulerLifecycle> staticLifecycle = mockStatic(JobSchedulerLifecycle.class)) {
            staticLifecycle.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            boolean sent = alarm.doAlarm(task("a@example.com, b@example.com, a@example.com"), execution());
            assertTrue(sent);
        }

        assertEquals("bridge-token-123", receivedToken.get());
        AlarmDispatchPayload payload = receivedPayload.get();
        assertEquals(99L, payload.executionId());
        assertEquals(7, payload.taskId());
        assertEquals("清理任务", payload.taskDesc());
        assertEquals("默认执行器", payload.executorName());
        assertEquals(java.util.List.of("a@example.com", "b@example.com"), payload.alarmEmails());
        assertEquals("TriggerMsg=dispatch error; HandleMsg=boom", payload.alarmContent());
    }

    @Test
    void skipsBlankEmailsAndReturnsFalseOnBridgeFailureOrMissingToken() {
        server.createContext("/internal/job-bridge/alarm", exchange -> {
            byte[] resp = ServerUtils.toJson(R.fail("bridge rejected")).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });

        JobServerProperties props = new JobServerProperties();
        props.setInternalToken("bridge-token-123");
        props.getBridge().setAlarmUrl(alarmUrl);
        EmailJobAlarm alarm = new EmailJobAlarm(props);

        assertTrue(alarm.doAlarm(task(" "), execution()));

        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        when(lifecycle.getJobExecutorMapper()).thenReturn(mock(JobExecutorMapper.class));
        try (MockedStatic<JobSchedulerLifecycle> staticLifecycle = mockStatic(JobSchedulerLifecycle.class)) {
            staticLifecycle.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            assertFalse(alarm.doAlarm(task("ops@example.com"), execution()));

            props.setInternalToken("");
            assertFalse(new EmailJobAlarm(props).doAlarm(task("ops@example.com"), execution()));
        }
    }

    private static JobTaskDO task(String email) {
        JobTaskDO info = new JobTaskDO();
        info.setId(7);
        info.setJobGroup(3);
        info.setName("清理任务");
        info.setAlarmEmail(email);
        return info;
    }

    private static JobExecutionDO execution() {
        JobExecutionDO log = new JobExecutionDO();
        log.setId(99L);
        log.setTriggerCode(500);
        log.setTriggerMsg("<b>dispatch</b><br>error");
        log.setHandleCode(500);
        log.setHandleMsg("<span>boom</span>");
        return log;
    }
}
