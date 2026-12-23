/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.datascope;

import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ScopeMode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

/**
 * 调度服务当前线程的数据范围状态持有器，使用普通 {@link ThreadLocal} 维护作用域栈，不跨线程继承
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JobDataScopeHolder {

    /**
     * 当前线程数据范围栈，支持临时切换写入规则或短暂关闭过滤后自动恢复
     */
    private static final ThreadLocal<Deque<ScopeState>> STACK = ThreadLocal.withInitial(ArrayDeque::new);

    /**
     * 线程数据范围帧
     *
     * @param header   来自主应用的只读/可写数据范围头
     * @param write    是否将查询改写为按 WRITE 规则校验
     * @param unscoped 是否跳过数据范围改写
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record ScopeState(JobScopeHeader header, boolean write, boolean unscoped) {
    }

    /**
     * 为当前请求绑定初始数据范围状态
     *
     * @param header 数据范围快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static void set(JobScopeHeader header) {
        Deque<ScopeState> deque = STACK.get();
        deque.clear();
        if (header != null) {
            deque.push(new ScopeState(header, false, false));
        } else {
            STACK.remove();
        }
    }

    /**
     * 清理当前线程绑定的全部数据范围帧
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static void clear() {
        STACK.remove();
    }

    /**
     * 读取当前栈顶数据范围状态
     *
     * @return {@link ScopeState} 当前状态，未绑定请求范围时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static ScopeState current() {
        Deque<ScopeState> deque = STACK.get();
        if (deque.isEmpty()) {
            STACK.remove();
            return null;
        }
        return deque.peek();
    }

    /**
     * 判断当前线程是否具有未豁免的数据范围上下文
     *
     * @return {@code boolean} 需要执行 SQL 数据范围过滤时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static boolean isScoped() {
        ScopeState state = current();
        return state != null && !state.unscoped();
    }

    /**
     * 判断当前调用方是否具备 {@code job.execution} 全量读权限，用于决定是否直接读取汇总日报表
     *
     * @return {@code boolean} 拥有全量读权限或当前未启用范围限制时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static boolean hasAllExecutionRead() {
        ScopeState state = current();
        if (state == null || state.unscoped()) {
            return true;
        }
        JobScopeHeader header = state.header();
        return header != null
            && header.execution() != null
            && header.execution().read() != null
            && header.execution().read().mode() == ScopeMode.ALL;
    }

    /**
     * 判断调用方是否被允许使用分组外地址手动触发任务
     *
     * @return {@code boolean} 获授执行器编辑权限时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static boolean canUseExternalTriggerAddress() {
        ScopeState state = current();
        return state != null && state.header() != null && state.header().canUseExternalTriggerAddress();
    }

    /**
     * 临时关闭数据范围限制执行动作，结束后恢复进入前状态
     *
     * @param action 待执行逻辑
     * @param <T>    返回值泛型
     * @return {@code T} 执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static <T> T callUnscoped(Supplier<T> action) {
        ScopeState previous = current();
        Deque<ScopeState> deque = STACK.get();
        deque.push(new ScopeState(previous == null ? null : previous.header(), false, true));
        try {
            return action.get();
        } finally {
            popFrame(deque);
        }
    }

    /**
     * 临时关闭数据范围限制执行无返回值动作，结束后恢复进入前状态
     *
     * @param action 待执行逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static void runUnscoped(Runnable action) {
        callUnscoped(() -> {
            action.run();
            return null;
        });
    }

    /**
     * 临时以 WRITE 规则执行查询，用于在修改、启停或删除前在事务内校验可写范围
     *
     * @param action 待执行查询逻辑
     * @param <T>    返回值泛型
     * @return {@code T} 查询结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static <T> T callWithWriteRules(Supplier<T> action) {
        ScopeState previous = current();
        Deque<ScopeState> deque = STACK.get();
        deque.push(new ScopeState(previous == null ? null : previous.header(), true, false));
        try {
            return action.get();
        } finally {
            popFrame(deque);
        }
    }

    /**
     * 弹出当前数据范围帧并在栈空时释放 ThreadLocal
     *
     * @param deque 当前线程作用域栈
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static void popFrame(Deque<ScopeState> deque) {
        if (!deque.isEmpty()) {
            deque.pop();
        }
        if (deque.isEmpty()) {
            STACK.remove();
        }
    }
}
