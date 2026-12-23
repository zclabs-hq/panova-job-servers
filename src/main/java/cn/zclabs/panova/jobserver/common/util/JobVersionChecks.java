/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.util;

import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

/**
 * 任务与执行器写入的版本号校验工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JobVersionChecks {

    /**
     * 校验版本号非空且不为负数（0 为合法初始版本）
     *
     * @param version 请求传入的版本号
     * @return {@code int} 合法的非负版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int requireVersion(Integer version) {
        if (version == null || version < 0) {
            throw BizException.of(ResultCode.BAD_REQUEST);
        }
        return version;
    }

    /**
     * 比对数据库当前版本与请求版本号，不一致时抛出并发冲突
     *
     * @param actualVersion   数据库当前版本
     * @param expectedVersion 请求版本号
     * @return {@code int} 校验通过的非负版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int assertMatches(Integer actualVersion, Integer expectedVersion) {
        int requiredVersion = requireVersion(expectedVersion);
        return assertMatches(actualVersion, requiredVersion);
    }

    /**
     * 比对数据库当前版本与已校验的非负版本号，不一致时抛出并发冲突
     *
     * @param actualVersion   数据库当前版本
     * @param expectedVersion 已校验的非负版本号
     * @return {@code int} 校验通过的非负版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int assertMatches(Integer actualVersion, int expectedVersion) {
        if (!Objects.equals(actualVersion, expectedVersion)) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        return expectedVersion;
    }

    /**
     * 检查更新或删除的影响行数，不为 1 时抛出并发冲突
     *
     * @param rows 数据库受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static void assertUpdated(int rows) {
        if (rows != 1) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
    }
}
