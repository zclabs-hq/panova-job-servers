/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;

/**
 * 执行器节点选择策略的基类
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public abstract class ExecutorRouter {

    /**
     * route address
     *
     * @param triggerParam 本次触发参数
     * @param group        执行器分组，提供候选地址及调用执行器使用的应用名和令牌
     * @return {@link Response} 选中的执行器地址及路由结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public abstract Response<String> route(TriggerRequest triggerParam, JobExecutorDO group);

}
