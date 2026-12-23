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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * 选择同一任务最近最少使用的在线执行器，选择和访问顺序更新共用任务锁
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public class ExecutorRouteLRU extends ExecutorRouter {

    /**
     * 各任务的地址访问顺序，内层状态以自身对象加锁
     */
    private static final ConcurrentMap<Integer, LinkedHashMap<String,
        String>> jobLRUMap = new ConcurrentHashMap<>();
    /**
     * 路由缓存失效时间
     */
    private static volatile long CACHE_VALID_TIME = 0;

    /**
     * 按原生策略选择执行节点
     *
     * @param jobId       任务标识
     * @param addressList 候选执行器地址
     * @return {@link String} 最近最少使用的执行器地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public String route(int jobId, List<String> addressList) {
        if (System.currentTimeMillis() > CACHE_VALID_TIME) {
            synchronized (jobLRUMap) {
                if (System.currentTimeMillis() > CACHE_VALID_TIME) {
                    jobLRUMap.clear();
                    CACHE_VALID_TIME = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1);
                }
            }
        }

        LinkedHashMap<String, String> lruItem = jobLRUMap.computeIfAbsent(jobId, _ -> new LinkedHashMap<>(16, 0.75f, true));
        synchronized (lruItem) {
            // 1. 新节点加入当前任务的访问顺序，离线节点从同一状态中移除
            for (String address : addressList) {
                if (!lruItem.containsKey(address)) {
                    lruItem.put(address, address);
                }
            }
            lruItem.keySet().removeIf(address -> !addressList.contains(address));

            // 2. 选择和更新访问顺序在同一任务锁内完成
            String eldestKey = lruItem.entrySet().iterator().next().getKey();
            return lruItem.get(eldestKey);
        }
    }

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        String address = route(triggerParam.getJobId(), addressList);
        return Response.ofSuccess(address);
    }

}
