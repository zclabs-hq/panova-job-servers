/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.assembler;

import cn.zclabs.panova.jobserver.common.mapstruct.JobMapStructConfiguration;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeHistoryVO;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobExecutionVO;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogGroupVO;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.controller.vo.task.JobTaskVO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobCodeVersionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Date;

/**
 * 将任务表对象转换为页面读模型，日期按原管理端格式输出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Mapper(config = JobMapStructConfiguration.class)
public interface JobReadAssembler {

    /**
     * 普通任务读模型刻意排除 GLUE 源码，代码读取另走独立权限
     *
     * @param task 任务表对象
     * @return {@link JobTaskVO} 任务页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobTaskVO toJob(JobTaskDO task);

    /**
     * 转换执行器分组与在线地址；只返回是否已设置通信令牌，不返回令牌原文
     * 持有令牌就能直接调用执行器任务接口、绕过用户的写权限，所以只有读权限的用户不能拿到它
     *
     * @param group 执行器分组表对象
     * @return {@link JobExecutorVO} 分组页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Mapping(target = "accessTokenFlag", source = "accessToken", qualifiedByName = "hasText")
    JobExecutorVO toGroup(JobExecutorDO group);

    /**
     * 转换历史执行记录，保留原管理端的时间文本
     *
     * @param log 执行记录表对象
     * @return {@link JobExecutionVO} 执行记录页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobExecutionVO toLog(JobExecutionDO log);

    /**
     * 独立代码读取接口才返回源码
     *
     * @param task 任务表对象
     * @return {@link JobCodeVO} 当前代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobCodeVO toGlue(JobTaskDO task);

    /**
     * 转换一条历史代码版本
     *
     * @param version 历史版本表对象
     * @return {@link JobCodeHistoryVO} 历史版本页面对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobCodeHistoryVO toGlueHistory(JobCodeVersionDO version);

    /**
     * 在固定调度时区格式化原生 Date
     *
     * @param date 原生日期，可为空
     * @return {@link String} 日期文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    default String format(Date date) {
        return date == null ? null : JobDateUtils.formatDateTime(date);
    }

    /**
     * 判断通信令牌是否已设置
     *
     * @param value 令牌原文，可为空
     * @return {@code boolean} 已设置时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Named("hasText")
    default boolean hasText(String value) {
        return StringUtils.isNotBlank(value);
    }

    /**
     * 转执行记录查询范围中的一个分组
     *
     * @param group 执行器分组
     * @return {@link JobLogGroupVO} 分组 ID 和名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    JobLogGroupVO toLogGroup(JobExecutorDO group);
}
