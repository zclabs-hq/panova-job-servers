/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route.strategy;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouter;
import com.xxl.job.core.openapi.executor.ExecutorBiz;
import com.xxl.job.core.openapi.executor.dto.IdleBeatRequest;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * 寻找空闲执行器的路由策略
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@Slf4j
public class ExecutorRouteBusyover extends ExecutorRouter {

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        StringBuilder idleBeatResultSB = new StringBuilder();
        for (String address : addressList) {
            // 检查该执行器上的当前任务是否空闲
            Response<String> idleBeatResult;
            try {
                ExecutorBiz executorBiz = JobSchedulerLifecycle.getExecutorBiz(address, group);
                assert executorBiz != null;
                idleBeatResult = executorBiz.idleBeat(new IdleBeatRequest(triggerParam.getJobId()));
            } catch (Exception e) {
                log.error("调度处理失败，errorType={}", e.getClass().getSimpleName());
                idleBeatResult = Response.ofFail(Chars.EMPTY + e);
            }
            idleBeatResultSB.append((!idleBeatResultSB.isEmpty()) ? "<br><br>" : Chars.EMPTY)
                .append(JobMessageSource.getString("jobconf_idleBeat")).append(Chars.FULL_WIDTH_COLON)
                .append("<br>").append(JobMessageSource.getString("joblog_field_executorAddress")).append(Chars.FULL_WIDTH_COLON).append(address)
                .append("<br>").append(JobMessageSource.getString("jobconf_response_code")).append(Chars.FULL_WIDTH_COLON).append(idleBeatResult.getCode())
                .append("<br>").append(JobMessageSource.getString("jobconf_response_message")).append(Chars.FULL_WIDTH_COLON).append(idleBeatResult.getMsg());

            // 选择第一个当前任务空闲的执行器，并保留已尝试地址的探测结果
            if (idleBeatResult.isSuccess()) {
                idleBeatResult.setMsg(idleBeatResultSB.toString());
                idleBeatResult.setData(address);
                return idleBeatResult;
            }
        }

        return Response.ofFail(idleBeatResultSB.toString());
    }

}
