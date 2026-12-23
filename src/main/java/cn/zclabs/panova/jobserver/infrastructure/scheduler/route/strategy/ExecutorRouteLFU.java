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

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * 选择同一任务使用次数最少的在线执行器，节点维护和计数更新共用任务锁
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public class ExecutorRouteLFU extends ExecutorRouter {

    /**
     * 各任务的地址使用计数，内层状态以自身对象加锁
     */
    private static final ConcurrentMap<Integer, HashMap<String, Integer>> jobLfuMap = new ConcurrentHashMap<>();
    /**
     * 路由缓存失效时间
     */
    private static volatile long CACHE_VALID_TIME = 0;

    /**
     * 按原生策略选择执行节点
     *
     * @param jobId       任务标识
     * @param addressList 候选执行器地址
     * @return {@link String} 使用频次最低的执行器地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public String route(int jobId, List<String> addressList) {
        if (System.currentTimeMillis() > CACHE_VALID_TIME) {
            synchronized (jobLfuMap) {
                if (System.currentTimeMillis() > CACHE_VALID_TIME) {
                    jobLfuMap.clear();
                    CACHE_VALID_TIME = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1);
                }
            }
        }

        HashMap<String, Integer> lfuItemMap = jobLfuMap.computeIfAbsent(jobId, _ -> new HashMap<>());
        synchronized (lfuItemMap) {
            // 1. 更新当前任务的节点集合，保留原生计数重置与首次随机值
            for (String address : addressList) {
                if (!lfuItemMap.containsKey(address) || lfuItemMap.get(address) > 1000000) {
                    lfuItemMap.put(address, new Random().nextInt(addressList.size()));
                }
            }
            lfuItemMap.keySet().removeIf(address -> !addressList.contains(address));

            // 2. 选择最少使用节点并递增计数，避免遍历期间被其他触发线程修改
            List<Map.Entry<String, Integer>> entries = new ArrayList<>(lfuItemMap.entrySet());
            entries.sort(Map.Entry.comparingByValue());
            Map.Entry<String, Integer> chosen = entries.getFirst();
            chosen.setValue(chosen.getValue() + 1);
            return chosen.getKey();
        }
    }

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        String address = route(triggerParam.getJobId(), addressList);
        return Response.ofSuccess(address);
    }

}
