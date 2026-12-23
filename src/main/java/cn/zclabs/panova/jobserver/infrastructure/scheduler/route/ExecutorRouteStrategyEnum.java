/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route;

import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.strategy.*;
import lombok.Getter;

/**
 * 选择任务执行器的路由策略
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@Getter
public enum ExecutorRouteStrategyEnum {

    /**
     * 使用第一个执行器地址
     */
    FIRST(JobMessageSource.getString("jobconf_route_first"), new ExecutorRouteFirst()),
    /**
     * 使用最后一个执行器地址
     */
    LAST(JobMessageSource.getString("jobconf_route_last"), new ExecutorRouteLast()),
    /**
     * 按任务轮询执行器地址
     */
    ROUND(JobMessageSource.getString("jobconf_route_round"), new ExecutorRouteRound()),
    /**
     * 随机选择执行器地址
     */
    RANDOM(JobMessageSource.getString("jobconf_route_random"), new ExecutorRouteRandom()),
    /**
     * 按任务 ID 使用一致性哈希
     */
    CONSISTENT_HASH(JobMessageSource.getString("jobconf_route_consistenthash"), new ExecutorRouteConsistentHash()),
    /**
     * 选择使用次数最少的地址
     */
    LEAST_FREQUENTLY_USED(JobMessageSource.getString("jobconf_route_lfu"), new ExecutorRouteLFU()),
    /**
     * 选择最久未使用的地址
     */
    LEAST_RECENTLY_USED(JobMessageSource.getString("jobconf_route_lru"), new ExecutorRouteLRU()),
    /**
     * 按顺序探测可用地址
     */
    FAILOVER(JobMessageSource.getString("jobconf_route_failover"), new ExecutorRouteFailover()),
    /**
     * 选择当前空闲的地址
     */
    BUSYOVER(JobMessageSource.getString("jobconf_route_busyover"), new ExecutorRouteBusyover()),
    /**
     * 向分组中全部执行器广播
     */
    SHARDING_BROADCAST(JobMessageSource.getString("jobconf_route_shard"), null);

    /**
     * 关联路由策略的显示名称和执行器选择逻辑
     *
     * @param title  显示名称
     * @param router 选择执行器的实现；分片广播时为空，由任务触发流程向所有地址派发
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    ExecutorRouteStrategyEnum(String title, ExecutorRouter router) {
        this.title = title;
        this.router = router;
    }

    /**
     * 路由策略显示名称
     */
    private final String title;
    /**
     * 执行器路由实现
     */
    private final ExecutorRouter router;

    /**
     * 按名称匹配执行器路由策略
     *
     * @param name        路由策略名称
     * @param defaultItem 未匹配时使用的策略
     * @return {@link ExecutorRouteStrategyEnum} 匹配结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public static ExecutorRouteStrategyEnum match(String name, ExecutorRouteStrategyEnum defaultItem) {
        if (name != null) {
            for (ExecutorRouteStrategyEnum item : ExecutorRouteStrategyEnum.values()) {
                if (item.name().equals(name)) {
                    return item;
                }
            }
        }
        return defaultItem;
    }

}
