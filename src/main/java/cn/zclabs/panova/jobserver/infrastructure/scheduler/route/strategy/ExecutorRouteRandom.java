/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route.strategy;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouter;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;

import java.util.List;
import java.util.Random;

/**
 * 随机选择执行器地址的策略
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public class ExecutorRouteRandom extends ExecutorRouter {

    /**
     * 路由随机数生成器
     */
    private static final Random localRandom = new Random();

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        String address = addressList.get(localRandom.nextInt(addressList.size()));
        return Response.ofSuccess(address);
    }

}
