/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;


/**
 * 任务阻塞处理策略，常量与 XXL-JOB 的 ExecutorBlockStrategyEnum 一一对应
 * <p>
 * 第三方枚举不能加注解，这里单独声明一份导出给前端，由测试保证两边常量相同
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public enum JobBlockStrategy {

    /**
     * 单机串行
     */
    SERIAL_EXECUTION,

    /**
     * 丢弃后续调度
     */
    DISCARD_LATER,

    /**
     * 覆盖之前调度
     */
    COVER_EARLY
}
