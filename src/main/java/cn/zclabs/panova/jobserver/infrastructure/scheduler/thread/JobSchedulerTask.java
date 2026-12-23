/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import org.jspecify.annotations.NonNull;

/**
 * 为调度引擎的异步任务清空调用线程数据范围，线程池拒绝回退执行后自动恢复外层范围
 *
 * @param action 原生调度动作
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
record JobSchedulerTask(Runnable action) implements Runnable {

    @Override
    public void run() {
        JobDataScopeHolder.runUnscoped(action);
    }

    @Override
    public @NonNull String toString() {
        return action.toString();
    }
}
