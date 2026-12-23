/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm;

import com.google.common.base.Splitter;
import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.common.core.R;
import cn.zclabs.panova.jobserver.infrastructure.config.JobServerProperties;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.security.InternalTokenInterceptor;
import com.xxl.job.core.context.XxlJobContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 任务失败邮件告警：通过内部 HTTP 桥接接口投递至主应用 {@code job-bridge}，
 * 由主应用消息中心按 {@code job.task.failed} 场景发往任务配置的告警邮箱
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
@Slf4j
@Component
public class EmailJobAlarm implements JobAlarm {

    /**
     * 告警变量中执行器名称的最大长度
     */
    public static final int EXECUTOR_NAME_MAX_LENGTH = 100;

    /**
     * 告警变量中任务名称的最大长度
     */
    public static final int TASK_DESC_MAX_LENGTH = 255;

    /**
     * 告警变量中失败详情的最大长度
     */
    public static final int ALARM_CONTENT_MAX_LENGTH = 2000;

    /**
     * 调度记录中的 HTML 标签，告警内容按纯文本发送
     */
    private static final Pattern TAG = Pattern.compile("<[^>]+>");

    /**
     * 调度服务配置属性
     */
    private final JobServerProperties properties;

    /**
     * 内部桥接 HTTP 客户端
     */
    private final RestClient restClient;

    /**
     * 构造邮件告警处理器并初始化带超时的 HTTP 客户端
     *
     * @param properties 调度服务与主应用桥接配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    public EmailJobAlarm(JobServerProperties properties) {
        this.properties = properties;
        int timeoutSeconds = Math.max(properties.getBridge().getTimeoutSeconds(), 1);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = RestClient.builder()
            .requestFactory(requestFactory)
            .build();
    }

    /**
     * 将失败告警通过内部 HTTP 协议推送到主应用消息中心，投递失败时返回 false 由监控线程重试
     *
     * @param info   当前任务配置
     * @param jobLog 当前失败的执行记录
     * @return {@code boolean} 未配置告警邮箱或已确认被主应用受理时为 true，投递失败时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    @Override
    public boolean doAlarm(JobTaskDO info, JobExecutionDO jobLog) {
        // 1. 读取告警邮箱并去重，未配置接收人时无需发送
        if (info == null || StringUtils.isBlank(info.getAlarmEmail())) {
            return true;
        }
        Set<String> emails = new LinkedHashSet<>(
            Splitter.on(Chars.COMMA).trimResults().omitEmptyStrings().splitToList(info.getAlarmEmail()));
        if (emails.isEmpty()) {
            return true;
        }

        // 2. 确认内部共享密钥和回调地址有效，缺失时拒绝静默丢弃告警
        String internalToken = properties.getInternalToken();
        String alarmUrl = properties.getBridge().getAlarmUrl();
        if (StringUtils.isBlank(internalToken) || StringUtils.isBlank(alarmUrl)) {
            log.error("任务失败告警配置缺失，无法投递主应用, logId={}", jobLog.getId());
            return false;
        }

        // 3. 组装告警负荷并 POST 到主应用 job-bridge 内部接口
        JobExecutorDO group = JobSchedulerLifecycle.getInstance().getJobExecutorMapper()
            .selectById(info.getJobGroup());
        AlarmDispatchPayload payload = new AlarmDispatchPayload(
            jobLog.getId(),
            info.getId(),
            StringUtils.abbreviate(StringUtils.defaultIfBlank(info.getName(), Chars.PLACEHOLDER), TASK_DESC_MAX_LENGTH),
            group == null ? Chars.PLACEHOLDER : StringUtils.abbreviate(group.getName(), EXECUTOR_NAME_MAX_LENGTH),
            List.copyOf(emails),
            alarmContent(jobLog));

        try {
            R<?> response = restClient.post()
                .uri(alarmUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header(InternalTokenInterceptor.INTERNAL_TOKEN_HEADER, internalToken)
                .body(payload)
                .retrieve()
                .body(R.class);
            if (response != null && response.success()) {
                return true;
            }
            log.error("主应用未确认任务告警接收, logId={}, code={}", jobLog.getId(), response == null ? null : response.code());
            return false;
        } catch (RuntimeException ex) {
            log.error("任务失败告警投递主应用失败, logId={}, errorType={}", jobLog.getId(), ex.getClass().getSimpleName(), ex);
            return false;
        }
    }

    /**
     * 告警内容：调度失败和执行失败的原因，去掉调度记录中的 HTML 标签
     *
     * @param jobLog 执行记录
     * @return {@link String} 纯文本告警内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    private static String alarmContent(JobExecutionDO jobLog) {
        StringBuilder content = new StringBuilder();
        if (jobLog.getTriggerCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
            content.append("TriggerMsg=").append(plain(jobLog.getTriggerMsg()));
        }
        if (jobLog.getHandleCode() > 0 && jobLog.getHandleCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
            if (!content.isEmpty()) {
                content.append(Chars.SEMICOLON_SPACE);
            }
            content.append("HandleMsg=").append(plain(jobLog.getHandleMsg()));
        }
        return StringUtils.abbreviate(content.isEmpty() ? Chars.PLACEHOLDER : content.toString(),
            ALARM_CONTENT_MAX_LENGTH);
    }

    /**
     * 去掉 HTML 标签并合并空白
     *
     * @param text 原文
     * @return {@link String} 纯文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    private static String plain(String text) {
        return text == null ? Chars.EMPTY : StringUtils.normalizeSpace(TAG.matcher(text).replaceAll(Chars.SPACE));
    }

    /**
     * 推送给主应用 {@code job-bridge} 的任务失败告警载荷
     *
     * @param executionId  执行记录 ID，作为消息中心幂等业务键
     * @param taskId       任务 ID
     * @param taskDesc     任务名称摘要
     * @param executorName 执行器名称摘要
     * @param alarmEmails  去重后的告警邮箱列表
     * @param alarmContent 去除 HTML 后的纯文本失败说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    public record AlarmDispatchPayload(long executionId,
                                       int taskId,
                                       String taskDesc,
                                       String executorName,
                                       List<String> alarmEmails,
                                       String alarmContent) {
    }
}
