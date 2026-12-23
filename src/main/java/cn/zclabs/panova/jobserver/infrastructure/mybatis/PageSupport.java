/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.mybatis;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.zclabs.panova.jobserver.common.core.PageQuery;
import cn.zclabs.panova.jobserver.common.core.RPage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;
import java.util.function.Function;

/**
 * MyBatis-Plus 分页与统一分页响应转换工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageSupport {

    /**
     * 转换通用分页查询为 MyBatis-Plus 分页参数
     *
     * @param pageQuery 分页查询对象
     * @param <T>       实体泛型
     * @return {@link IPage} 分页对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static <T> IPage<T> toPage(PageQuery pageQuery) {
        PageQuery query = Objects.requireNonNullElseGet(pageQuery, PageQuery::new);
        return new Page<>(query.normalizedPageNo(), query.normalizedPageSize());
    }

    /**
     * 转换 MyBatis-Plus 分页结果并映射每行对象
     *
     * @param page   MyBatis-Plus 分页结果
     * @param mapper 行转换函数
     * @param <S>    源类型
     * @param <T>    目标类型
     * @return {@link RPage} 统一分页响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static <S, T> RPage<T> toResult(IPage<S> page, Function<? super S, ? extends T> mapper) {
        return RPage.of(page.getCurrent(), page.getSize(), page.getTotal(), page.getRecords()).map(mapper);
    }
}
