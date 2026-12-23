/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import lombok.Getter;

/**
 * 执行器地址来源；原管理逻辑将零视为自动注册、非零视为手动地址；数据库值保持原样
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
public enum JobExecutorAddressMode {

    /**
     * 自动汇总在线注册节点
     */
    AUTOMATIC(0),
    /**
     * 使用管理端提交的地址列表
     */
    MANUAL(1);

    /**
     * 写入 address_type 列的原生整数值
     */
    @Getter
    private final int nativeValue;

    /**
     * 登记地址来源对应的原生整数值
     *
     * @param nativeValue 原生地址类型整数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutorAddressMode(int nativeValue) {
        this.nativeValue = nativeValue;
    }

    /**
     * 解释原生 addressType，不修改写入数据库的数值
     *
     * @param nativeValue 原生地址类型整数
     * @return {@link JobExecutorAddressMode} 地址来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public static JobExecutorAddressMode fromNativeValue(int nativeValue) {
        return nativeValue == AUTOMATIC.nativeValue ? AUTOMATIC : MANUAL;
    }
}
