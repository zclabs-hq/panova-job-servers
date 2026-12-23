/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.exception;

import java.io.Serial;

/**
 * Executor 通信中断后，终止命令可能已执行；调用方只能查询结果，不能自动重派
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public class JobOutcomeUnknownException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = -5937051457674027925L;

    /**
     * 标识需要核查的终止结果，不保存可能包含参数的远程异常文本
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobOutcomeUnknownException() {
        super("job.management.pending");
    }
}
