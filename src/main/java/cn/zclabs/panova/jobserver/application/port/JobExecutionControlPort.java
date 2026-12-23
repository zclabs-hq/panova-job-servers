/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.port;

import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;

/**
 * 通过官方执行器协议读取单次任务日志和终止任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public interface JobExecutionControlPort {

    /**
     * 从指定行读取执行器保存的任务日志
     *
     * @param execution 执行记录
     * @param fromLine  起始行
     * @return {@link JobLogTailVO} 本次读到的日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobLogTailVO readTail(JobExecution execution, int fromLine);

    /**
     * 向执行器发送一次终止命令，确认成功后通过任务完成处理流程更新执行记录
     *
     * @param execution 执行记录
     * @param taskId    当前任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    void kill(JobExecution execution, int taskId);
}
