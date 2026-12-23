/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/**
 * XXL-JOB 执行日报的持久化记录
 *
 * @author xuxueli
 * @since 1.0.0 - 2026-07-25
 */
@Getter
@Setter
public class JobDailyReportDO {

    /**
     * 记录主键
     */
    private Integer id;
    /**
     * 日报统计日期
     */
    private Date triggerDay;

    /**
     * 运行中次数
     */
    private int runningCount;
    /**
     * 成功次数
     */
    private int sucCount;
    /**
     * 失败次数
     */
    private int failCount;

    /**
     * 更新时间
     */
    private Date updateTime;

}
