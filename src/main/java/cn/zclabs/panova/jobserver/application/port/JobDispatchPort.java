/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.port;

/**
 * 手动触发任务的调度引擎边界，成功表示已接收派发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public interface JobDispatchPort {

    /**
     * 将手动触发请求交给原生触发线程池，不等待任务运行结束
     *
     * @param taskId        任务 ID
     * @param executorParam 本次覆盖的执行参数
     * @param addressList   本次覆盖的执行器地址
     * @return {@code boolean} 请求进入触发线程池时为 true，线程池已满时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    boolean trigger(int taskId, String executorParam, String addressList);
}
