/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.repository;

import java.util.List;

/**
 * 自动注册执行器节点的管理查询与分组删除接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public interface JobRegistryRepository {

    /**
     * 查询指定执行器的在线注册地址
     *
     * @param appName 执行器标识
     * @return {@link List} 排序并去重的地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    List<String> findOnlineAddresses(String appName);

    /**
     * 删除执行器分组后清理对应注册节点
     *
     * @param appName 执行器标识
     * @return {@code int} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int removeByAppName(String appName);
}
