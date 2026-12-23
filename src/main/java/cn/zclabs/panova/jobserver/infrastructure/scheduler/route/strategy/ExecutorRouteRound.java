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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 按任务计数轮询执行器地址的策略
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public class ExecutorRouteRound extends ExecutorRouter {

    /**
     * 按任务保存的轮询计数
     */
    private static final ConcurrentMap<Integer, AtomicInteger> routeCountEachJob = new ConcurrentHashMap<>();
    /**
     * 路由缓存失效时间
     */
    private static long CACHE_VALID_TIME = 0;

    /**
     * 递增任务轮询计数
     *
     * @param jobId 任务标识
     * @return {@code int} 当前任务的轮询次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private static int count(int jobId) {
        // 缓存到期时清空各任务的轮询计数
        if (System.currentTimeMillis() > CACHE_VALID_TIME) {
            routeCountEachJob.clear();
            CACHE_VALID_TIME = System.currentTimeMillis() + 1000 * 60 * 60 * 24;
        }

        AtomicInteger count = routeCountEachJob.get(jobId);
        if (count == null || count.get() > 1000000) {
            // 随机设置轮询起点，分散首次调度压力
            count = new AtomicInteger(new Random().nextInt(100));
        } else {
            count.addAndGet(1);
        }
        routeCountEachJob.put(jobId, count);
        return count.get();
    }

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        String address = addressList.get(count(triggerParam.getJobId()) % addressList.size());
        return Response.ofSuccess(address);
    }

}
