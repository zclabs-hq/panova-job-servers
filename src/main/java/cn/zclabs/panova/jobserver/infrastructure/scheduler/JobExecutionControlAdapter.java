/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssembler;
import cn.zclabs.panova.jobserver.application.exception.JobOutcomeUnknownException;
import cn.zclabs.panova.jobserver.application.port.JobExecutionControlPort;
import cn.zclabs.panova.jobserver.controller.vo.execution.JobLogTailVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecution;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n.JobMessageSource;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.openapi.executor.ExecutorBiz;
import com.xxl.job.core.openapi.executor.dto.KillRequest;
import com.xxl.job.core.openapi.executor.dto.LogData;
import com.xxl.job.core.openapi.executor.dto.LogRequest;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * 通过官方执行器协议读取日志和终止任务
 * 无法确认终止命令或结果保存是否成功时，通知调用方核查执行记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Component
@RequiredArgsConstructor
public class JobExecutionControlAdapter implements JobExecutionControlPort {

    /**
     * 执行记录到引擎持久化对象的映射
     */
    private final JobPersistenceAssembler jobPersistenceAssembler;

    @Override
    public JobLogTailVO readTail(JobExecution execution, int fromLine) {
        try {
            // 1. 按执行记录确定执行器，分组或地址缺失时拒绝读取
            ExecutorBiz executorBiz = executorBiz(execution);
            if (executorBiz == null) {
                throw BizException.i18n("job.management.log-read-failed");
            }

            // 2. 从指定行读取日志，执行器拒绝请求时按读取失败处理
            var response = executorBiz.log(new LogRequest(execution.getId(), execution.getTriggerTime().getTime(), fromLine));
            if (response.getCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
                throw BizException.i18n("job.management.log-read-failed");
            }
            LogData data = response.getData();
            if (data == null) {
                return null;
            }

            // 3. 结合执行状态判断日志是否结束，并转义正文中的 HTML
            boolean end = data.isEnd() || (data.getFromLineNum() > data.getToLineNum()
                && execution.getHandleCode() > 0);
            return JobLogTailVO.builder()
                .fromLineNum(data.getFromLineNum())
                .toLineNum(data.getToLineNum())
                .logContent(escapeNativeLog(data.getLogContent()))
                .end(end)
                .build();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BizException.i18n("job.management.log-read-failed");
        }
    }

    @Override
    public void kill(JobExecution execution, int taskId) {
        // 1. 分组或地址缺失时命令尚未发出，可明确返回终止失败
        ExecutorBiz executorBiz = executorBiz(execution);
        if (executorBiz == null) {
            throw BizException.i18n("job.management.kill-failed");
        }

        // 2. 终止命令只发送一次，网络异常后无法判断执行器是否已经执行
        try {
            var response = executorBiz.kill(new KillRequest(taskId));
            if (response.getCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
                throw BizException.i18n("job.management.kill-failed");
            }

            // 3. 执行器确认终止成功后，通过任务完成处理流程更新执行记录
            execution.setHandleCode(XxlJobContext.HANDLE_CODE_FAIL);
            execution.setHandleMsg("%s:%s".formatted(JobMessageSource.getString("joblog_kill_log_byman"),
                StringUtils.defaultString(response.getMsg())));
            execution.setHandleTime(JobDateUtils.now());
            if (JobDataScopeHolder.callUnscoped(
                () -> JobSchedulerLifecycle.getInstance().getJobCompleter()
                    .complete(jobPersistenceAssembler.toExecutionDO(execution))) == 0) {
                throw BizException.i18n("job.management.kill-not-running");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new JobOutcomeUnknownException();
        }
    }

    /**
     * 按执行记录所属分组创建执行器客户端，请求携带该分组的应用名和通信令牌
     * 分组只用于通信鉴权，不受当前用户的执行器数据范围限制
     *
     * @param execution 执行记录
     * @return {@link ExecutorBiz} 执行器客户端；分组已删除或地址为空时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static ExecutorBiz executorBiz(JobExecution execution) {
        JobExecutorDO group = JobDataScopeHolder.callUnscoped(() -> JobSchedulerLifecycle.getInstance()
            .getJobExecutorMapper().selectById(execution.getJobGroup()));
        return JobSchedulerLifecycle.getExecutorBiz(execution.getExecutorAddress(), group);
    }

    /**
     * 保留原管理端可换行、加粗的日志标记，其余 HTML 均转义
     *
     * @param raw 执行器返回的日志正文
     * @return {@link String} 可安全展示的日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static String escapeNativeLog(String raw) {
        if (StringUtils.isBlank(raw)) {
            return raw;
        }
        String marked = raw.replace("<br>", "###TAG_BR###")
            .replace("<b>", "###TAG_BOLD###").replace("</b>", "###TAG_BOLD_END###");
        return HtmlUtils.htmlEscape(marked).replace("###TAG_BR###", "<br>")
            .replace("###TAG_BOLD###", "<b>").replace("###TAG_BOLD_END###", "</b>");
    }
}
