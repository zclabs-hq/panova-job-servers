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
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * 按顺序探测在线执行器的故障转移路由
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@Slf4j
public class ExecutorRouteFailover extends ExecutorRouter {

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        StringBuilder beatResultSB = new StringBuilder();
        for (String address : addressList) {
            // 检查当前执行器能否正常响应
            Response<String> beatResult;
            try {
                ExecutorBiz executorBiz = JobSchedulerLifecycle.getExecutorBiz(address, group);
                assert executorBiz != null;
                beatResult = executorBiz.beat();
            } catch (Exception e) {
                log.error("调度处理失败，errorType={}", e.getClass().getSimpleName());
                beatResult = Response.ofFail(JobMessageSource.getString("jobconf_route_failed"));
            }
            beatResultSB.append((!beatResultSB.isEmpty()) ? "<br><br>" : Chars.EMPTY)
                .append(JobMessageSource.getString("jobconf_beat")).append(Chars.FULL_WIDTH_COLON)
                .append("<br>").append(JobMessageSource.getString("joblog_field_executorAddress")).append(Chars.FULL_WIDTH_COLON).append(address)
                .append("<br>").append(JobMessageSource.getString("jobconf_response_code")).append(Chars.FULL_WIDTH_COLON).append(beatResult.getCode())
                .append("<br>").append(JobMessageSource.getString("jobconf_response_message")).append(Chars.FULL_WIDTH_COLON).append(beatResult.getMsg());

            // 选择第一个响应成功的执行器，并保留已尝试地址的探测结果
            if (beatResult.isSuccess()) {

                beatResult.setMsg(beatResultSB.toString());
                beatResult.setData(address);
                return beatResult;
            }
        }
        return Response.ofFail(beatResultSB.toString());

    }
}
