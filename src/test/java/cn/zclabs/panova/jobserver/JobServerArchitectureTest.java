/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.transaction.annotation.Transactional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * 校验独立调度中心与 panova-boot 的隔离边界及分层约束
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@AnalyzeClasses(packages = "cn.zclabs.panova.jobserver", importOptions = ImportOption.DoNotIncludeTests.class)
class JobServerArchitectureTest {

    /**
     * GPL-3.0 隔离边界，禁止引用 panova-boot 任何业务模块或基础设施类
     */
    @ArchTest
    static final ArchRule NO_PANOVA_BOOT_DEPENDENCIES = noClasses()
        .should().dependOnClassesThat().resideInAnyPackage(
            "cn.zclabs.panova.modules..",
            "cn.zclabs.panova.infrastructure..",
            "cn.zclabs.panova.common..");

    /**
     * 控制器不直接注入仓储接口或 Mapper
     */
    @ArchTest
    static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORY_OR_MAPPER = noClasses()
        .that().resideInAPackage("..controller..")
        .and().resideOutsideOfPackage("..controller.vo..")
        .should().dependOnClassesThat().resideInAnyPackage("..domain.repository..", "..persistence.mapper..");

    /**
     * 应用服务不直接注入 Mapper
     */
    @ArchTest
    static final ArchRule SERVICES_DO_NOT_DEPEND_ON_MAPPER = noClasses()
        .that().resideInAPackage("..application.service..")
        .should().dependOnClassesThat().resideInAPackage("..persistence.mapper..");

    /**
     * Guard 只读不写库、不开事务
     */
    @ArchTest
    static final ArchRule GUARDS_ARE_READ_ONLY = noClasses()
        .that().resideInAPackage("..application.guard..")
        .should().dependOnClassesThat().resideInAPackage("..persistence.mapper..")
        .orShould().beAnnotatedWith(Transactional.class);

    /**
     * Guard 方法不声明事务注解
     */
    @ArchTest
    static final ArchRule GUARD_METHODS_ARE_NON_TRANSACTIONAL = noMethods()
        .that().areDeclaredInClassesThat().resideInAPackage("..application.guard..")
        .should().beAnnotatedWith(Transactional.class);

    /**
     * 领域层不携带 MyBatis-Plus 持久化注解
     */
    @ArchTest
    static final ArchRule DOMAIN_HAS_NO_PERSISTENCE_ANNOTATIONS = noClasses()
        .that().resideInAPackage("..domain..")
        .should().beAnnotatedWith(TableName.class);

    /**
     * 领域层字段不携带 MyBatis-Plus 持久化注解
     */
    @ArchTest
    static final ArchRule DOMAIN_FIELDS_HAVE_NO_PERSISTENCE_ANNOTATIONS = noFields()
        .that().areDeclaredInClassesThat().resideInAPackage("..domain..")
        .should().beAnnotatedWith(TableField.class)
        .orShould().beAnnotatedWith(TableId.class)
        .orShould().beAnnotatedWith(TableLogic.class);
}
