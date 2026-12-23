/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.startup;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import jakarta.servlet.ServletContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

/**
 * 应用初始化完成后输出启动摘要与非敏感配置状态，监听端口以 WebServer 实际监听值为准
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationStartupLogger {

    /**
     * 当前应用上下文，用于排除子上下文传播的就绪事件
     */
    private final ApplicationContext applicationContext;

    /**
     * 仅在当前 Web 应用就绪后打印，避免启动检查失败时误报成功
     *
     * @param event 应用就绪事件，包含启动耗时和实际上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @EventListener(ApplicationReadyEvent.class)
    public void logStartup(ApplicationReadyEvent event) {
        // 子上下文事件会向父上下文传播，只处理当前 Servlet 应用的就绪事件，避免重复输出
        if (event.getApplicationContext() != applicationContext
            || !(applicationContext instanceof ServletWebServerApplicationContext webContext)) {
            return;
        }
        Environment environment = webContext.getEnvironment();
        String[] profiles = environment.getActiveProfiles();

        // 未显式激活环境时使用默认环境，覆盖通过 spring.profiles.default 配置 local 的情况
        if (profiles.length == 0) {
            profiles = environment.getDefaultProfiles();
        }

        // Servlet 用空字符串表示根路径，日志中统一显示为斜杠
        String contextPath = Optional.ofNullable(webContext.getServletContext())
            .map(ServletContext::getContextPath)
            .filter(path -> !path.isEmpty())
            .orElse(Chars.SLASH);

        // 事件未携带耗时时显示未知，避免用零耗时误导排查
        String elapsed = Optional.ofNullable(event.getTimeTaken())
            .map(duration -> "%d ms".formatted(duration.toMillis()))
            .orElse("未知");

        // 只输出密钥是否已配置，严禁在日志中暴露任何明文密钥
        String internalTokenState = configState(environment.getProperty("panova.job.internal-token"));
        String accessTokenState = configState(environment.getProperty("panova.job.scheduler.access-token"));
        String alarmUrl = StringUtils.defaultIfBlank(environment.getProperty("panova.job.bridge.alarm-url"), "未配置");

        // 读取 WebServer 实际监听端口，确保 server.port=0 时输出分配后的端口
        log.info("应用启动完成，应用名称={}，运行环境={}，监听端口={}，上下文路径={}，启动耗时={}，内网密钥={}，执行器令牌={}，告警回调={}",
            environment.getProperty("spring.application.name", "panova-job-server"), String.join(Chars.COMMA, profiles),
            Objects.requireNonNull(webContext.getWebServer()).getPort(), contextPath, elapsed,
            internalTokenState, accessTokenState, alarmUrl);
    }

    /**
     * 将敏感配置值转换为脱敏后的状态文本
     *
     * @param value 配置原始值
     * @return {@link String} 非空白返回“已配置”，否则返回“未配置”
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static String configState(String value) {
        return StringUtils.isNotBlank(value) ? "已配置" : "未配置";
    }
}
