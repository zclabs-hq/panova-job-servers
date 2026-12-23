/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.application.port.JobDispatchPort;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * 调用原生手动触发线程池，沿用重试和路由参数语义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@Component
public class JobDispatchAdapter implements JobDispatchPort {

    @Override
    public boolean trigger(int taskId, String executorParam, String addressList) {
        return JobSchedulerLifecycle.getInstance().getJobTriggerPoolManager()
            .trigger(taskId, TriggerTypeEnum.MANUAL, -1, null,
                StringUtils.defaultString(executorParam), addressList);
    }
}
