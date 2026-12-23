/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 验证调度端向执行器请求固定日志语言，不受发起请求的界面语言影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class JobExecutorClientLanguageTest {

    @Test
    void requestsChineseExecutorMessagesForPersistedLogs() throws Exception {
        AtomicReference<String> language = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            language.set(exchange.getRequestHeaders().getFirst("Accept-Language"));
            byte[] response = "{\"code\":200,\"msg\":\"操作成功\",\"data\":null}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        LocaleContextHolder.setLocale(Locale.US);
        try (var lifecycle = mockStatic(JobSchedulerLifecycle.class, CALLS_REAL_METHODS)) {
            JobSchedulerLifecycle instance = mock(JobSchedulerLifecycle.class);
            when(instance.getTimeout()).thenReturn(3);
            lifecycle.when(JobSchedulerLifecycle::getInstance).thenReturn(instance);
            JobExecutorDO group = new JobExecutorDO();
            group.setAppName("language-test");
            group.setAccessToken("language-test-token");
            String address = "http://127.0.0.1:%d".formatted(server.getAddress().getPort());

            var client = JobSchedulerLifecycle.getExecutorBiz(address, group);
            assertThat(client).isNotNull();
            assertThat(client.beat().isSuccess()).isTrue();
            assertThat(language.get()).isEqualTo("zh-CN");
            assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.US);
        } finally {
            LocaleContextHolder.resetLocaleContext();
            server.stop(0);
        }
    }
}
