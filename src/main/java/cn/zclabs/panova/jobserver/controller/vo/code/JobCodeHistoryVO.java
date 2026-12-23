/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.controller.vo.code;


/**
 * 任务代码历史版本
 *
 * @param id         代码历史版本 ID
 * @param jobId      任务 ID
 * @param glueType   任务运行类型
 * @param glueSource 代码正文
 * @param glueRemark 代码备注
 * @param addTime    创建时间
 * @param updateTime 更新时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobCodeHistoryVO(Integer id, Integer jobId, String glueType, String glueSource,
                               String glueRemark, String addTime, String updateTime) {
}
