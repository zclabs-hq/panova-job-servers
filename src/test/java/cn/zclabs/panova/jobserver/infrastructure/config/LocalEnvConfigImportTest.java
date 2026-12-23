/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.bootstrap.DefaultBootstrapContext;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证本地环境配置从当前进程工作目录读取 {@code .env/.env.local}，不跨目录读取兄弟仓库配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class LocalEnvConfigImportTest {

    @Test
    void loadsLocalEnvAndModularConfigFromWorkingDirectory(@TempDir Path tempRoot) throws Exception {
        Path jobDir = tempRoot.getFileSystem().getPath(tempRoot.toString(), "panova-job-server");
        writeEnv(jobDir.getFileSystem().getPath(jobDir.toString(), ".env", ".env.local"), """
            SERVER_PORT=8095
            PANOVA_JOB_DB_HOST=standalone-db.internal
            PANOVA_JOB_DB_PORT=15432
            PANOVA_JOB_DB_NAME=panova_job_custom
            """);

        Properties loaded = runConfigProbeInDirectory(jobDir);

        assertEquals("jdbc:postgresql://standalone-db.internal:15432/panova_job_custom",
            loaded.getProperty("spring.datasource.url"));
        assertEquals("8095", loaded.getProperty("server.port"));
        assertEquals("false", loaded.getProperty("mybatis-plus.global-config.banner"));
        assertEquals("graceful", loaded.getProperty("server.shutdown"));
        assertEquals("PanovaJobHikariPool", loaded.getProperty("spring.datasource.hikari.pool-name"));
    }

    @Test
    void fallsBackToDefaultsAndIgnoresSiblingDirectoryWhenLocalEnvMissing(@TempDir Path tempRoot) throws Exception {
        Path otherDir = tempRoot.getFileSystem().getPath(tempRoot.toString(), "other-workspace");
        Path siblingJobDir = tempRoot.getFileSystem().getPath(tempRoot.toString(), "panova-job-server");
        Files.createDirectories(otherDir);
        writeEnv(siblingJobDir.getFileSystem().getPath(siblingJobDir.toString(), ".env", ".env.local"), """
            SERVER_PORT=8099
            PANOVA_JOB_DB_HOST=sibling-db.internal
            """);

        Properties loaded = runConfigProbeInDirectory(otherDir);

        assertEquals("jdbc:postgresql://localhost:5432/panova_job",
            loaded.getProperty("spring.datasource.url"));
        assertEquals("8090", loaded.getProperty("server.port"));
    }

    /**
     * 子进程入口，在指定进程工作目录下加载 local 配置并输出关键属性
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public static void main(String[] args) {
        StandardEnvironment environment = new StandardEnvironment();
        ConfigDataEnvironmentPostProcessor.applyTo(
            environment, new DefaultResourceLoader(), new DefaultBootstrapContext(), "local");
        Properties output = new Properties();
        copyProperty(environment, output, "spring.datasource.url");
        copyProperty(environment, output, "server.port");
        copyProperty(environment, output, "mybatis-plus.global-config.banner");
        copyProperty(environment, output, "server.shutdown");
        copyProperty(environment, output, "spring.datasource.hikari.pool-name");
        output.forEach((k, v) -> System.out.println(k + "=" + v));
    }

    private static void copyProperty(StandardEnvironment environment, Properties output, String key) {
        String value = environment.getProperty(key);
        if (value != null) {
            output.setProperty(key, value);
        }
    }

    private static void writeEnv(Path target, String content) throws IOException {
        Files.createDirectories(target.getParent());
        Files.writeString(target, content, StandardCharsets.UTF_8);
    }

    private static Properties runConfigProbeInDirectory(Path workingDirectory) throws Exception {
        String javaBin = ProcessHandle.current().info().command().orElse("java");
        Process process = new ProcessBuilder(
            javaBin,
            "-cp",
            System.getProperty("java.class.path"),
            LocalEnvConfigImportTest.class.getName())
            .directory(workingDirectory.toFile())
            .redirectErrorStream(true)
            .start();
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, () -> "Config probe failed:\n" + stdout);
        Properties properties = new Properties();
        try (var reader = new java.io.StringReader(stdout)) {
            properties.load(reader);
        }
        return properties;
    }
}
