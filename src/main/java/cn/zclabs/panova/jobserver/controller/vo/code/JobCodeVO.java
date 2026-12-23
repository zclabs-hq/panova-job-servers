/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.code;


/**
 * 当前任务代码
 *
 * @param id             任务 ID
 * @param jobGroup       执行器分组 ID
 * @param glueType       任务运行类型
 * @param glueSource     代码正文
 * @param glueRemark     代码备注
 * @param glueUpdatetime 代码更新时间
 * @param version        所属任务的配置版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobCodeVO(Integer id, Integer jobGroup, String glueType, String glueSource,
                        String glueRemark, String glueUpdatetime, Integer version) {
}
