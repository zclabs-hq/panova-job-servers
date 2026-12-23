/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 独立调度服务端与主应用通信的配置属性，包含内网鉴权密钥与告警回调地址
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "panova.job")
public class JobServerProperties {

    /**
     * 主应用 job-bridge 与调度端之间的内网共享密钥，必须非空才允许管理请求
     */
    private String internalToken = "";

    /**
     * 告警回调桥接配置
     */
    private Bridge bridge = new Bridge();

    /**
     * 主应用告警桥接回调配置
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Getter
    @Setter
    public static class Bridge {

        /**
         * 主应用失败告警回调地址
         */
        private String alarmUrl = "http://localhost:8080/internal/job-bridge/alarm";

        /**
         * 调用主应用告警回调的超时秒数
         */
        private int timeoutSeconds = 5;
    }
}
