/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.core;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.ObjectUtils;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通用分页查询参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class PageQuery implements Serializable {

    @Serial
    private static final long serialVersionUID = 4234103917849950164L;

    /**
     * 默认每页条数
     */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /**
     * 页码（从 1 开始）
     */
    @Min(1)
    private Integer pageNo = 1;

    /**
     * 每页条数
     */
    @Min(1)
    private Integer pageSize = DEFAULT_PAGE_SIZE;

    /**
     * 排序方向
     */
    private String order = "desc";

    /**
     * 获取归一化页码
     *
     * @return {@code long} 至少为 1 的页码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public long normalizedPageNo() {
        Integer safePageNo = ObjectUtils.getIfNull(pageNo, 1);
        return safePageNo < 1 ? 1L : safePageNo.longValue();
    }

    /**
     * 获取归一化分页大小
     *
     * @return {@code long} 至少为 1 的分页大小
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public long normalizedPageSize() {
        Integer safePageSize = ObjectUtils.getIfNull(pageSize, DEFAULT_PAGE_SIZE);
        return safePageSize < 1 ? DEFAULT_PAGE_SIZE : safePageSize.longValue();
    }
}
