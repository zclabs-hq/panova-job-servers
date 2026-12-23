/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;


/**
 * 任务运行模式，常量与 XXL-JOB 的 GlueTypeEnum 一一对应
 * <p>
 * 第三方枚举不能加注解，这里单独声明一份导出给前端，由测试保证两边常量相同
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public enum JobGlueType {

    /**
     * 执行器中的 Bean
     */
    BEAN,

    /**
     * Groovy 脚本
     */
    GLUE_GROOVY,

    /**
     * Shell 脚本
     */
    GLUE_SHELL,

    /**
     * Python 3 脚本
     */
    GLUE_PYTHON,

    /**
     * Python 2 脚本
     */
    GLUE_PYTHON2,

    /**
     * Node.js 脚本
     */
    GLUE_NODEJS,

    /**
     * PowerShell 脚本
     */
    GLUE_POWERSHELL,

    /**
     * PHP 脚本
     */
    GLUE_PHP
}
