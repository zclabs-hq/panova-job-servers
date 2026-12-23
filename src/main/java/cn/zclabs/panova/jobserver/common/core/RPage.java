/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.core;

import com.google.common.math.LongMath;
import lombok.Builder;
import org.apache.commons.lang3.ObjectUtils;

import java.math.RoundingMode;
import java.util.List;
import java.util.function.Function;

/**
 * 通用分页响应对象
 *
 * @param pageNo     当前页码（从 1 开始）
 * @param pageSize   每页条数
 * @param total      总条数
 * @param totalPages 总页数
 * @param data       当前页数据列表
 * @param <T>        数据泛型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public record RPage<T>(long pageNo, long pageSize, long total, long totalPages, List<T> data) {

    /**
     * 构造分页结果并自动计算总页数
     *
     * @param pageNo   当前页码
     * @param pageSize 每页条数
     * @param total    总条数
     * @param data     当前页数据列表
     * @param <T>      数据泛型
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Builder
    public static <T> RPage<T> of(long pageNo, long pageSize, long total, List<T> data) {
        return new RPage<>(pageNo, pageSize, total, calcTotalPages(total, pageSize), ObjectUtils.getIfNull(data, List.of()));
    }

    /**
     * 转换当前分页数据元素类型
     *
     * @param mapper 行转换函数
     * @param <U>    目标类型
     * @return {@link RPage} 转换后的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public <U> RPage<U> map(Function<? super T, ? extends U> mapper) {
        List<U> mapped = data.stream().<U>map(mapper).toList();
        return new RPage<>(pageNo, pageSize, total, totalPages, mapped);
    }

    /**
     * 计算总页数
     *
     * @param total    总条数
     * @param pageSize 每页条数
     * @return {@code long} 总页数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static long calcTotalPages(long total, long pageSize) {
        if (total <= 0) {
            return 0;
        }
        long safePageSize = pageSize <= 0 ? 1 : pageSize;
        return LongMath.divide(total, safePageSize, RoundingMode.CEILING);
    }
}
