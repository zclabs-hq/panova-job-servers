/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.datascope;

import java.util.List;

/**
 * 主应用 {@code job-bridge} 透传到调度端的数据范围快照与地址授权标识
 * <p>
 * 按资源与读写动作携带模式和结构化筛选树；调度端仅允许白名单字段与白名单操作符参与 SQL 编译
 *
 * @param executor                     执行器（job.executor）读写数据范围
 * @param task                         任务（job.task）读写数据范围
 * @param execution                    执行记录（job.execution）读写数据范围
 * @param canUseExternalTriggerAddress 调用方是否拥有分组外触发地址所需的执行器编辑权限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobScopeHeader(ResourceScope executor,
                             ResourceScope task,
                             ResourceScope execution,
                             boolean canUseExternalTriggerAddress) {

    /**
     * 单个数据资源的读写规则对
     *
     * @param read  读范围规则
     * @param write 写范围规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record ResourceScope(ScopeRule read, ScopeRule write) {
    }

    /**
     * 单个动作的数据范围模式及自定义筛选树列表（多角色之间按 OR 合并）
     *
     * @param mode    范围模式（ALL、NONE 或 CUSTOM）
     * @param filters CUSTOM 模式下的筛选表达式根节点集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record ScopeRule(ScopeMode mode, List<FilterNode> filters) {
    }

    /**
     * 跨进程传递的数据范围模式
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public enum ScopeMode {
        /**
         * 全量可见或可写
         */
        ALL,

        /**
         * 不可见或不可写任何行
         */
        NONE,

        /**
         * 按白名单字段筛选树过滤
         */
        CUSTOM
    }

    /**
     * 结构化筛选表达式节点，兼容 Panova {@code FilterExpression} 的分组与规则树结构
     *
     * @param nodeType 节点类型（GROUP 或 RULE）
     * @param logic    分组连接符（AND 或 OR）
     * @param children 子节点集合
     * @param fieldKey 白名单字段标识
     * @param operator 筛选操作符名称
     * @param value    筛选比较值（标量、数组或双端区间）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record FilterNode(String nodeType,
                             String logic,
                             List<FilterNode> children,
                             String fieldKey,
                             String operator,
                             Object value) {
    }
}
