/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutorAddressMode;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouteStrategyEnum;
import com.xxl.job.core.constant.ExecutorBlockStrategyEnum;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.openapi.executor.ExecutorBiz;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.core.StringTool;
import com.xxl.tool.error.ThrowableTool;
import com.xxl.tool.http.IPTool;
import com.xxl.tool.response.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 按原生路由与 Executor 协议派发任务并记录触发结果
 *
 * @author xuxueli 17/7/13.
 * @since 1.0.0 - 2026-07-12
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class JobTriggerManager {


    /**
     * 执行记录 Mapper
     */
    private final JobExecutionMapper jobExecutionMapper;

    /**
     * 执行器 Mapper
     */
    private final JobExecutorMapper jobExecutorMapper;

    /**
     * 任务 Mapper
     */
    private final JobTaskMapper jobTaskMapper;


    /**
     * 读取任务与执行器配置，按原生分片规则逐节点派发
     *
     * @param jobId                 任务标识
     * @param triggerType           触发来源
     * @param failRetryCount        失败重试次数，负数时使用任务配置的次数
     * @param executorShardingParam 分片参数，格式为“序号/总数”，失败重试时传入原分片，只派发到对应节点；
     *                              为 null 时分片广播任务派发到全部在线节点
     * @param executorParam         本次执行参数，为 null 时使用任务配置的参数
     * @param addressList           本次指定的执行器地址，为空时使用执行器分组的地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public void trigger(int jobId,
                        TriggerTypeEnum triggerType,
                        int failRetryCount,
                        String executorShardingParam,
                        String executorParam,
                        String addressList) {

        // 1. 读取任务配置与执行器地址，保留任务不存在时的原生返回语义
        JobTaskDO jobInfo = jobTaskMapper.selectById(jobId);
        if (jobInfo == null) {
            log.warn(">>>>>>>>>>>> trigger fail, jobId invalid，jobId={}", jobId);
            return;
        }
        if (executorParam != null) {
            jobInfo.setExecutorParam(executorParam);
        }
        int finalFailRetryCount = failRetryCount >= 0 ? failRetryCount : jobInfo.getExecutorFailRetryCount();
        JobExecutorDO group = jobExecutorMapper.selectById(jobInfo.getJobGroup());

        // 2. 本次指定地址优先于执行器分组地址
        if (StringTool.isNotBlank(addressList)) {
            group.setAddressType(JobExecutorAddressMode.MANUAL.getNativeValue());
            group.setAddressList(addressList.trim());
        }

        // 3. 广播任务逐节点派发，其余任务沿用指定分片
        int[] shardingParam = null;
        Date triggerTime = new Date();
        if (executorShardingParam != null) {
            String[] shardingArr = executorShardingParam.split(Chars.SLASH);
            if (shardingArr.length == 2 && StringTool.isNumeric(shardingArr[0]) && StringTool.isNumeric(shardingArr[1])) {
                shardingParam = new int[2];
                shardingParam[0] = Integer.parseInt(shardingArr[0]);
                shardingParam[1] = Integer.parseInt(shardingArr[1]);
            }
        }
        if (ExecutorRouteStrategyEnum.SHARDING_BROADCAST == ExecutorRouteStrategyEnum.match(jobInfo
            .getExecutorRouteStrategy(), null)
            && ObjectUtils.isNotEmpty(group.getRegistryList())
            && shardingParam == null) {
            for (int i = 0; i < group.getRegistryList().size(); i++) {
                processTrigger(group, jobInfo, finalFailRetryCount, triggerType, triggerTime, i,
                    group.getRegistryList().size());
            }
        } else {
            if (shardingParam == null) {
                shardingParam = new int[]{0, 1};
            }
            processTrigger(group, jobInfo, finalFailRetryCount, triggerType, triggerTime, shardingParam[0],
                shardingParam[1]);
        }

    }

    /**
     * 为一次节点派发建立执行记录，再回写原生触发结果
     *
     * @param group               执行器分组，在线节点列表可能为空
     * @param jobInfo             任务配置，已按本次执行参数覆盖
     * @param finalFailRetryCount 本次实际采用的失败重试次数
     * @param triggerType         触发来源，写入执行记录的触发说明
     * @param triggerTime         同一次触发内各分片共用的触发时刻
     * @param index               分片序号，从 0 开始
     * @param total               分片总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void processTrigger(JobExecutorDO group,
                                JobTaskDO jobInfo,
                                int finalFailRetryCount,
                                TriggerTypeEnum triggerType,
                                Date triggerTime,
                                int index,
                                int total) {

        // 1. 确定阻塞、路由和重试参数后保存执行记录 ID
        ExecutorBlockStrategyEnum blockStrategy = ExecutorBlockStrategyEnum.match(jobInfo
            .getExecutorBlockStrategy(), ExecutorBlockStrategyEnum.SERIAL_EXECUTION);
        ExecutorRouteStrategyEnum executorRouteStrategyEnum = ExecutorRouteStrategyEnum.match(jobInfo
            .getExecutorRouteStrategy(), null);
        String shardingParam = (ExecutorRouteStrategyEnum
            .SHARDING_BROADCAST == executorRouteStrategyEnum) ? String.valueOf(index).concat(Chars.SLASH).concat(String
            .valueOf(total)) : null;

        // 执行记录必须先入库，Executor 回调才有可关联的日志 ID
        JobExecutionDO jobLog = new JobExecutionDO();
        jobLog.setJobGroup(jobInfo.getJobGroup());
        jobLog.setJobId(jobInfo.getId());
        jobLog.setTriggerTime(triggerTime);
        jobExecutionMapper.insert(jobLog);
        log.debug(">>>>>>>>>>> xxl-job trigger start, jobId:{}", jobLog.getJobId());

        // 2. 组装官方 Executor 触发请求
        TriggerRequest triggerParam = new TriggerRequest();
        triggerParam.setJobId(jobInfo.getId());
        triggerParam.setExecutorHandler(jobInfo.getExecutorHandler());
        triggerParam.setExecutorParams(jobInfo.getExecutorParam());
        triggerParam.setExecutorBlockStrategy(jobInfo.getExecutorBlockStrategy());
        triggerParam.setExecutorTimeout(jobInfo.getExecutorTimeout());
        triggerParam.setLogId(jobLog.getId());
        triggerParam.setLogDateTime(jobLog.getTriggerTime().getTime());
        triggerParam.setGlueType(jobInfo.getGlueType());
        triggerParam.setGlueSource(jobInfo.getGlueSource());
        triggerParam.setGlueUpdatetime(jobInfo.getGlueUpdatetime().getTime());
        triggerParam.setBroadcastIndex(index);
        triggerParam.setBroadcastTotal(total);

        // 3. 按分片或路由策略确定实际地址
        String address = null;
        Response<String> routeAddressResult = null;
        try {
            if (ObjectUtils.isNotEmpty(group.getRegistryList())) {
                if (ExecutorRouteStrategyEnum.SHARDING_BROADCAST == executorRouteStrategyEnum) {
                    if (index < group.getRegistryList().size()) {
                        address = group.getRegistryList().get(index);
                    } else {
                        address = group.getRegistryList().getFirst();
                    }
                } else {
                    routeAddressResult = executorRouteStrategyEnum.getRouter().route(triggerParam, group);
                    if (routeAddressResult.isSuccess()) {
                        address = routeAddressResult.getData();
                    }
                }
            } else {
                routeAddressResult = Response.of(XxlJobContext.HANDLE_CODE_FAIL,
                    JobMessageSource.getString("jobconf_trigger_address_empty"));
            }
        } catch (RuntimeException ex) {
            // 路由失败仍回写明确失败状态，避免预先插入的记录永久停留在 0/0
            routeAddressResult = Response.of(XxlJobContext.HANDLE_CODE_FAIL, JobMessageSource.getString("jobconf_route_failed"));
            log.error("执行器路由失败，jobId={}, logId={}, errorType={}",
                jobInfo.getId(), jobLog.getId(), ex.getClass().getSimpleName());
        }

        // 4. 向实际节点派发，保留网络结果不确定的原生触发记录
        Response<String> triggerResult;
        if (address != null) {
            triggerResult = doTrigger(triggerParam, address, group);
        } else {
            triggerResult = Response.of(XxlJobContext.HANDLE_CODE_FAIL, JobMessageSource.getString("jobconf_route_failed"));
        }

        // 5. 记录本次配置与派发结果供执行记录查看
        StringBuilder triggerMsgSb = new StringBuilder();
        triggerMsgSb.append(JobMessageSource.getString("jobconf_trigger_type")).append(Chars.FULL_WIDTH_COLON).append(triggerType
            .getTitle());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobconf_trigger_admin_address"))
            .append(Chars.FULL_WIDTH_COLON).append(IPTool.getIp());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobconf_trigger_exe_regtype")).append(Chars.FULL_WIDTH_COLON)
            .append(JobExecutorAddressMode.fromNativeValue(group.getAddressType()) == JobExecutorAddressMode.AUTOMATIC
                ? JobMessageSource.getString("jobgroup_field_addressType_0")
                : JobMessageSource.getString("jobgroup_field_addressType_1"));
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobconf_trigger_exe_regaddress"))
            .append(Chars.FULL_WIDTH_COLON).append(group.getRegistryList());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_executorRouteStrategy"))
            .append(Chars.FULL_WIDTH_COLON).append(executorRouteStrategyEnum == null
                ? jobInfo.getExecutorRouteStrategy() : executorRouteStrategyEnum.getTitle());
        if (shardingParam != null) {
            triggerMsgSb.append(Chars.LEFT_PAREN).append(shardingParam).append(Chars.RIGHT_PAREN);
        }
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_executorBlockStrategy"))
            .append(Chars.FULL_WIDTH_COLON).append(blockStrategy.getTitle());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_timeout")).append(Chars.FULL_WIDTH_COLON)
            .append(jobInfo.getExecutorTimeout());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_executorFailRetryCount"))
            .append(Chars.FULL_WIDTH_COLON).append(finalFailRetryCount);

        // 附加 Executor 返回的触发结果
        triggerMsgSb.append("<br><br><span style=\"color:#00c0ef;\" > >>>>>>>>>>>").append(JobMessageSource
            .getString("jobconf_trigger_run")).append("<<<<<<<<<<< </span><br>");
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("joblog_field_executorAddress")).append(Chars.FULL_WIDTH_COLON);
        if (StringTool.isNotBlank(address)) {
            triggerMsgSb.append(address);
        } else if (routeAddressResult != null && !routeAddressResult.isSuccess() && routeAddressResult.getMsg() != null) {
            triggerMsgSb.append(JobMessageSource.getString("jobconf_route_failed"))
                .append(Chars.FULL_WIDTH_COLON).append(routeAddressResult.getMsg());
        } else {
            triggerMsgSb.append(JobMessageSource.getString("jobconf_route_failed"));
        }
        if (StringTool.isNotBlank(jobInfo.getExecutorHandler())) {
            triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_executorHandler")).append(Chars.FULL_WIDTH_COLON).append(jobInfo.getExecutorHandler());
        }
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("jobinfo_field_executorparam"))
            .append(Chars.FULL_WIDTH_COLON).append(jobInfo.getExecutorParam());
        triggerMsgSb.append("<br>").append(JobMessageSource.getString("joblog_field_triggerMsg")).append(Chars.FULL_WIDTH_COLON);
        if (triggerResult.isSuccess()) {
            triggerMsgSb.append(JobMessageSource.getString("jobconf_trigger_success"));
        } else if (triggerResult.getMsg() != null) {
            triggerMsgSb.append(JobMessageSource.getString("jobconf_trigger_error"))
                .append(Chars.FULL_WIDTH_COLON).append(triggerResult.getMsg());
        } else {
            triggerMsgSb.append(JobMessageSource.getString("jobconf_trigger_failed"));
        }

        // 6. 最后回写触发状态和说明
        jobLog.setExecutorAddress(address);
        jobLog.setExecutorHandler(jobInfo.getExecutorHandler());
        jobLog.setExecutorParam(jobInfo.getExecutorParam());
        jobLog.setExecutorShardingParam(shardingParam);
        jobLog.setExecutorFailRetryCount(finalFailRetryCount);
        jobLog.setTriggerCode(triggerResult.getCode());
        jobLog.setTriggerMsg(triggerMsgSb.toString());
        jobExecutionMapper.updateTriggerInfo(jobLog);

        log.debug(">>>>>>>>>>> xxl-job trigger end, jobId:{}", jobLog.getJobId());
    }

    /**
     * 向选中的 Executor 发送官方触发请求
     *
     * @param triggerParam 已关联执行记录 ID 的触发请求
     * @param address      路由选中的执行器地址
     * @param group        执行器分组，提供请求头中的应用名和令牌
     * @return {@link Response} Executor 派发结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private Response<String> doTrigger(TriggerRequest triggerParam, String address, JobExecutorDO group) {
        try {
            // 1. 复用对应地址与执行器令牌的官方协议客户端
            ExecutorBiz executorBiz = JobSchedulerLifecycle.getExecutorBiz(address, group);

            // 2. 发送触发请求
            assert executorBiz != null;
            Response<String> runResult = executorBiz.trigger(triggerParam);

            // 3. 保留 Executor 的原始返回码和消息
            String runResultSB = JobMessageSource.getString("jobconf_trigger_run") + Chars.FULL_WIDTH_COLON
                + "<br>" + JobMessageSource.getString("joblog_field_executorAddress") + Chars.FULL_WIDTH_COLON + address
                + "<br>" + JobMessageSource.getString("jobconf_response_code") + Chars.FULL_WIDTH_COLON + runResult.getCode()
                + "<br>" + JobMessageSource.getString("jobconf_response_message") + Chars.FULL_WIDTH_COLON + runResult.getMsg();

            // 异常返回沿用原生失败语义
            runResult.setMsg(runResultSB);
            return runResult;
        } catch (Exception e) {
            log.error("Executor 触发请求失败，address={}, errorType={}", address, e.getClass().getSimpleName());
            return Response.of(XxlJobContext.HANDLE_CODE_FAIL, ThrowableTool.toString(e));
        }
    }

}
