/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 独立 GPL-3.0 任务调度服务端启动类，与主应用仅通过跨进程 HTTP JSON 通信
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@SpringBootApplication
@MapperScan(basePackages = "cn.zclabs.panova.jobserver.infrastructure.persistence.mapper", annotationClass = Mapper.class)
public class PanovaJobServerApplication {

    /**
     * 启动独立任务调度服务端
     *
     * @param args 命令行参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    static void main(String[] args) {
        SpringApplication.run(PanovaJobServerApplication.class, args);
    }
}
