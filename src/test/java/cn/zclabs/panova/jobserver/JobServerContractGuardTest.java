/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver;

import com.baomidou.mybatisplus.annotation.TableLogic;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对调度中心环境变量一致性、SPDX 版权头、持久层开关与国际化工件约束
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class JobServerContractGuardTest {

    /**
     * YAML 配置中引用环境变量的占位符匹配模式
     */
    private static final Pattern YAML_ENV_VAR = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]+)(?::[^}]*)?}");

    /**
     * .env 示例文件中定义的环境变量键名
     */
    private static final Pattern DOT_ENV_VAR = Pattern.compile("^([A-Z][A-Z0-9_]+)=", Pattern.MULTILINE);

    @Test
    void yamlEnvironmentVariablesMatchExampleAndReadmes() throws IOException {
        Set<String> yamlVars = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(Path.of("src/main/resources"))) {
            List<Path> yamlFiles = walk
                .filter(Files::isRegularFile)
                .filter(path -> path.toString().endsWith(".yaml") || path.toString().endsWith(".yml"))
                .toList();
            for (Path file : yamlFiles) {
                Matcher matcher = YAML_ENV_VAR.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    yamlVars.add(matcher.group(1));
                }
            }
        }
        Set<String> exampleVars = new TreeSet<>();
        Matcher envMatcher = DOT_ENV_VAR.matcher(Files.readString(Path.of(".env/.env.example"), StandardCharsets.UTF_8));
        while (envMatcher.find()) {
            exampleVars.add(envMatcher.group(1));
        }
        assertThat(yamlVars).containsExactlyInAnyOrderElementsOf(exampleVars);

        for (String readme : List.of("README.md", "README.en.md")) {
            String content = Files.readString(Path.of(readme), StandardCharsets.UTF_8);
            for (String var : yamlVars) {
                assertThat(content).as("%s contains %s", readme, var).contains(var);
            }
        }
    }

    @Test
    void persistenceConfigDisablesGlobalAssignIdAndLogicDelete() throws Exception {
        String persistenceYaml = Files.readString(Path.of("src/main/resources/config/persistence.yaml"), StandardCharsets.UTF_8);
        assertThat(persistenceYaml).doesNotContain("assign_id");
        assertThat(persistenceYaml).doesNotContain("logic-delete-field");

        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*")));
        for (BeanDefinition bd : scanner.findCandidateComponents("cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject")) {
            Class<?> type = Class.forName(bd.getBeanClassName());
            for (var field : type.getDeclaredFields()) {
                assertThat(field.isAnnotationPresent(TableLogic.class))
                    .as("%s.%s must not declare @TableLogic", type.getSimpleName(), field.getName())
                    .isFalse();
            }
        }
    }

    @Test
    void allJavaFilesCarryGplSpdxHeaderWithoutEmailOrLegacyNotice() throws IOException {
        try (Stream<Path> walk = Files.walk(Path.of("src"))) {
            List<Path> javaFiles = walk
                .filter(Files::isRegularFile)
                .filter(path -> path.toString().endsWith(".java"))
                .toList();
            assertThat(javaFiles).isNotEmpty();
            for (Path file : javaFiles) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                String[] lines = content.split("\n");
                StringBuilder headerBuilder = new StringBuilder();
                for (int i = 0; i < Math.min(20, lines.length); i++) {
                    headerBuilder.append(lines[i]).append('\n');
                }
                String header = headerBuilder.toString();
                assertThat(header).as("%s SPDX header", file).contains("SPDX-License-Identifier: GPL-3.0-only");
                assertThat(header).as("%s legacy notice", file).doesNotContain("All Rights Reserved");
                for (String line : lines) {
                    if (line.contains("@author")) {
                        assertThat(line).as("%s author email", file).doesNotContain("@" + "zclabs").doesNotContain(".com");
                    }
                }
            }
        }
    }

    @Test
    void messageBundlesDoNotUseForbiddenVerb() throws IOException {
        Pattern forbiddenVerb = Pattern.compile("(?i)\\b[A-Za-z0-9_$-]*re[s]olve[A-Za-z0-9_$-]*\\b");
        try (Stream<Path> walk = Files.walk(Path.of("src/main/resources/job-i18n"))) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                assertThat(forbiddenVerb.matcher(text).find()).as("%s forbidden verb", file).isFalse();
            }
        }
    }
}
