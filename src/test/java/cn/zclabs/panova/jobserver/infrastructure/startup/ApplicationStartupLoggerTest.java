/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.startup;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import java.net.InetAddress;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 隔离 Web 容器验证启动摘要，不装配数据库或调度核心线程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@ExtendWith(OutputCaptureExtension.class)
class ApplicationStartupLoggerTest {

    @Test
    void logsDefaultProfileAndActualRandomPort(CapturedOutput output) {
        try (var context = application().run()) {
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            assertThat(port).isPositive();
            assertThat(output.getOut()).contains("应用启动完成，应用名称=startup-test，运行环境=local，监听端口=%d，上下文路径=/，启动耗时="
                .formatted(port));
            assertThat(output.getOut()).contains("内网密钥=未配置，执行器令牌=未配置，告警回调=未配置");
            assertThat(output.getOut()).doesNotContain("监听端口=0，");
            assertThat(output.getOut()).doesNotContain("[]");
        }
    }

    @Test
    void logsConfiguredTokenStateWithoutLeakingPlaintextSecret(CapturedOutput output) {
        String internalSecret = "secret-internal-token-value";
        String accessSecret = "secret-access-token-value";
        try (var context = application().run(
            "--panova.job.internal-token=" + internalSecret,
            "--panova.job.scheduler.access-token=" + accessSecret,
            "--panova.job.bridge.alarm-url=http://127.0.0.1:8080/internal/job-bridge/alarm")) {
            assertThat(output.getOut()).contains(
                "内网密钥=已配置，执行器令牌=已配置，告警回调=http://127.0.0.1:8080/internal/job-bridge/alarm");
            assertThat(output.getOut()).doesNotContain(internalSecret, accessSecret);
        }
    }

    @Test
    void logsExplicitProfilesAndActualContextPath(CapturedOutput output) {
        try (var context = application().run("--spring.profiles.active=prod,qa", "--server.servlet.context-path=/job")) {
            assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("prod", "qa");
            assertThat(output.getOut()).contains("运行环境=prod,qa，", "上下文路径=/job，");
        }
    }

    @Test
    void doesNotLogSuccessWhenStartupRunnerFails(CapturedOutput output) {
        assertThatThrownBy(() -> application().run("--test.fail-startup=true"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("startup check failed");
        assertThat(output.getAll()).doesNotContain("应用启动完成，");
    }

    /**
     * 通过独立配置源启动最小 Web 应用，避免读取外部数据库与调度配置
     *
     * @return {@link SpringApplication} 无业务依赖的测试启动器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private SpringApplication application() {
        SpringApplication application = new SpringApplication(TestConfiguration.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setRegisterShutdownHook(false);
        application.setDefaultProperties(Map.of(
            "spring.config.location", "optional:classpath:/startup-logger-test.yaml",
            "spring.application.name", "startup-test",
            "spring.profiles.default", "local",
            "server.port", "0"));
        return application;
    }

    /**
     * 只注册 WebServer、启动日志和用于模拟失败的启动检查
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Configuration(proxyBeanMethods = false)
    @Import(ApplicationStartupLogger.class)
    static class TestConfiguration {

        @Bean
        TomcatServletWebServerFactory webServerFactory(Environment environment) {
            var factory = new TomcatServletWebServerFactory(0);
            factory.setAddress(InetAddress.getLoopbackAddress());
            factory.setContextPath(environment.getProperty("server.servlet.context-path", Chars.EMPTY));
            return factory;
        }

        @Bean
        ApplicationRunner startupCheck(Environment environment) {
            return arguments -> {
                if (environment.getProperty("test.fail-startup", Boolean.class, false)) {
                    throw new IllegalStateException("startup check failed");
                }
            };
        }
    }
}
