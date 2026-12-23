/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import com.google.common.primitives.Ints;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.cron.CronExpression;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.ScheduleTypeEnum;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 按迁入的原生调度类型校验配置并计算触发时间
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
@Component
@RequiredArgsConstructor
public class JobScheduleCalculator {

    /**
     * 一次调度预览最多返回的触发时间数
     */
    private static final int PREVIEW_LIMIT = 5;

    /**
     * 任务领域对象与引擎输入的映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;

    /**
     * 校验原生 NONE、CRON、FIX_RATE 配置
     *
     * @param type 调度类型
     * @param conf 调度配置
     * @return {@link ScheduleTypeEnum} 已识别类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public ScheduleTypeEnum validate(String type, String conf) {
        ScheduleTypeEnum schedule = ScheduleTypeEnum.match(type, null);
        if (schedule == null) {
            throw BizException.i18n("job.management.schedule-invalid");
        }
        if (schedule == ScheduleTypeEnum.CRON && (conf == null || !CronExpression.isValidExpression(conf))) {
            throw BizException.i18n("job.management.schedule-invalid");
        }
        if (schedule == ScheduleTypeEnum.FIX_RATE) {
            Integer rate = conf == null ? null : Ints.tryParse(conf);
            if (rate == null || rate < 1) {
                throw BizException.i18n("job.management.schedule-invalid");
            }
        }
        return schedule;
    }

    /**
     * 从原生调度实现计算下一次有效时间
     *
     * @param task  任务配置
     * @param after 起算时间
     * @return {@link Date} 下一次时间；无法触发时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public Date next(JobTask task, Date after) {
        ScheduleTypeEnum type = validate(task.getScheduleType(), task.getScheduleConf());
        JobTaskDO input = jobPersistenceAssembler.toTaskDO(task);
        try {
            return type.getScheduleType().generateNextTriggerTime(input, after);
        } catch (Exception ex) {
            throw BizException.i18n("job.management.schedule-invalid");
        }
    }

    /**
     * 最多预览五次触发时间，保持原管理端返回格式
     *
     * @param type 调度类型
     * @param conf 调度配置
     * @return {@link List} 上海时区的日期文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    public List<String> preview(String type, String conf) {
        if (StringUtils.isBlank(type) || StringUtils.isBlank(conf)) {
            return List.of();
        }
        JobTask task = new JobTask();
        task.setScheduleType(type);
        task.setScheduleConf(conf);
        List<String> result = new ArrayList<>(PREVIEW_LIMIT);
        Date current = JobDateUtils.now();
        for (int index = 0; index < PREVIEW_LIMIT; index++) {
            current = next(task, current);
            if (current == null) {
                break;
            }
            result.add(JobDateUtils.formatDateTime(current));
        }
        return result;
    }
}
