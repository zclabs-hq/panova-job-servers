/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

/**
 * 调度扫描回写任务触发时间的条件更新参数
 *
 * @param id                      任务 ID
 * @param triggerLastTime         新的上次触发时间
 * @param triggerNextTime         新的下次触发时间
 * @param triggerStatus           目标调度状态，0 表示停止调度，其余保持运行态
 * @param expectedTriggerNextTime 扫描时的原下次触发时间
 * @param expectedScheduleVersion 扫描时的原调度版本号
 * @param expectedScheduleType    扫描时的调度类型
 * @param expectedScheduleConf    扫描时的调度配置，null 转为空串
 * @param expectedMisfireStrategy 逾期时需核对的过期策略，非逾期传 null
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
public record JobScheduleUpdateParam(int id,
                                     long triggerLastTime,
                                     long triggerNextTime,
                                     int triggerStatus,
                                     long expectedTriggerNextTime,
                                     long expectedScheduleVersion,
                                     String expectedScheduleType,
                                     String expectedScheduleConf,
                                     String expectedMisfireStrategy) {
}
