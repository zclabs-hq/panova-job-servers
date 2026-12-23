/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.*;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.alarm.JobAlarmer;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.complete.JobCompleter;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.*;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.JobTriggerManager;
import com.xxl.job.core.constant.Const;
import com.xxl.job.core.openapi.executor.ExecutorBiz;
import com.xxl.tool.core.StringTool;
import com.xxl.tool.http.HttpTool;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.DependsOn;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 管理 XXL-JOB Admin 的单实例生命周期、原生辅助线程和 Executor 协议客户端
 * 辅助器按原版顺序启动、按相反顺序停止，避免扫描线程先于触发池启动
 *
 * @author xuxueli 2017-04-28
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@Component
@DependsOn("jobMessageSource")
@RequiredArgsConstructor
@Slf4j
@DependsOnDatabaseInitialization
public class JobSchedulerLifecycle implements InitializingBean, DisposableBean {


    /**
     * 当前调度实例
     */
    private static JobSchedulerLifecycle adminConfig = null;

    /**
     * 读取当前调度实例，供原生静态调度调用链使用
     *
     * @return {@link JobSchedulerLifecycle} 当前实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public static JobSchedulerLifecycle getInstance() {
        return adminConfig;
    }

    @Override
    public void afterPropertiesSet() {
        // 1. 令牌按执行器分组保存，初始化的默认分组不带令牌，启动时补上默认通信令牌，让两端令牌一致
        initializeExecutorAccessTokens();

        // 2. 先发布单实例引用，再按原版顺序启动辅助器
        adminConfig = this;
        doStart();
    }

    /**
     * 为尚未设置令牌的执行器分组写入默认通信令牌
     * 令牌来自部署配置，迁移脚本初始化默认分组时无法写入；补齐后各分组可在执行器管理中单独修改，已设置的令牌不会被覆盖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void initializeExecutorAccessTokens() {
        String accessToken = jobSchedulerProperties.accessToken();
        if (StringTool.isBlank(accessToken)) {
            throw new IllegalStateException("PANOVA_JOB_ACCESS_TOKEN must not be blank");
        }
        int updated = JobDataScopeHolder.callUnscoped(() -> jobExecutorMapper.updateBlankAccessToken(accessToken));
        if (updated > 0) {
            log.info("已为 {} 个未设置令牌的执行器分组写入内置执行器令牌", updated);
        }
    }

    @Override
    public void destroy() {
        // 1. 按启动顺序的反向依次停止，先退出扫描再关闭触发池
        doStop();
    }

    /**
     * 触发线程池，供手动触发、重试和子任务派发使用
     */
    @Getter
    private JobTriggerPoolManager jobTriggerPoolManager;
    /**
     * 执行器注册管理器，供官方 AdminBiz 协议回调使用
     */
    @Getter
    private JobRegistryManager jobRegistryManager;
    /**
     * 失败告警监控器
     */
    private JobFailAlarmMonitorManager jobFailAlarmMonitorManager;
    /**
     * 回调与完成管理器，供官方回调协议处理执行结果
     */
    @Getter
    private JobCompletionManager jobCompletionManager;
    /**
     * 日报与日志清理管理器
     */
    private JobLogReportManager jobLogReportManager;
    /**
     * 预读与时间环管理器
     */
    private JobScheduleManager jobScheduleManager;

    /**
     * 按原版依赖顺序启动六个调度辅助器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void doStart() {
        // 1. 触发池先启动，供完成处理、过期补发和扫描线程提交任务
        jobTriggerPoolManager = new JobTriggerPoolManager();
        jobTriggerPoolManager.start();

        // 2. 启动 Executor 注册与在线节点监控
        jobRegistryManager = new JobRegistryManager();
        jobRegistryManager.start();

        // 3. 启动失败重试和告警监控
        jobFailAlarmMonitorManager = new JobFailAlarmMonitorManager();
        jobFailAlarmMonitorManager.start();

        // 4. 启动回调与丢失结果处理，依赖已启动的触发池
        jobCompletionManager = new JobCompletionManager();
        jobCompletionManager.start();

        // 5. 启动日报汇总与历史日志清理
        jobLogReportManager = new JobLogReportManager();
        jobLogReportManager.start();

        // 6. 最后启动扫描和时间环，避免任务派发早于触发池就绪
        jobScheduleManager = new JobScheduleManager();
        jobScheduleManager.start();

        log.info("调度引擎启动完成");
    }

    /**
     * 按原版顺序反向停止六个调度辅助器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private void doStop() {
        // 1. 停止预读与时间环，等待当前扫描和已入环任务退出
        jobScheduleManager.stop();

        // 2. 停止日报与清理
        jobLogReportManager.stop();

        // 3. 停止回调与丢失结果处理
        jobCompletionManager.stop();

        // 4. 停止失败告警监控
        jobFailAlarmMonitorManager.stop();

        // 5. 停止注册节点监控
        jobRegistryManager.stop();

        // 6. 最后关闭触发池
        jobTriggerPoolManager.stop();

        log.info("调度引擎已停止");
    }


    /**
     * 按执行器地址、令牌和应用名缓存的协议客户端
     */
    private static final ConcurrentMap<String, ExecutorBiz> executorBizRepository = new ConcurrentHashMap<>();
    /**
     * 协议客户端缓存上限，超出后整体清空，避免令牌或地址频繁变化时无限增长
     */
    private static final int EXECUTOR_BIZ_CACHE_MAX_SIZE = 1000;

    /**
     * 按地址和执行器分组获取官方 Executor 协议客户端
     *
     * @param address 执行器地址
     * @param group   执行器分组，提供请求头中的应用名和令牌
     * @return {@link ExecutorBiz} 协议客户端；地址或分组为空时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public static ExecutorBiz getExecutorBiz(String address, JobExecutorDO group) {
        // 1. 空地址或分组沿用原生返回 null 的语义
        if (StringTool.isBlank(address) || group == null) {
            return null;
        }

        // 2. 令牌或应用名变化后使用新的客户端，不复用旧请求头
        address = address.trim();
        String accessToken = group.getAccessToken();
        String appName = group.getAppName();
        String cacheKey = String.join(Chars.PIPE, address, accessToken, appName);
        ExecutorBiz executorBiz = executorBizRepository.get(cacheKey);
        if (executorBiz != null) {
            return executorBiz;
        }

        // 3. 以执行器分组的令牌、应用名与超时创建官方 Executor 客户端
        int timeoutMillis = JobSchedulerLifecycle.getInstance().getTimeout() * 1000;
        executorBiz = HttpTool.createClient()
            .url(address)
            .connectTimeout(timeoutMillis)
            .readTimeout(timeoutMillis)
            .header(Const.XXL_JOB_ACCESS_TOKEN, accessToken)
            .header(Const.XXL_JOB_APPNAME, appName)
            .header(HttpHeaders.ACCEPT_LANGUAGE, ServerI18nUtils.LOG_LOCALE.toLanguageTag())
            .proxy(ExecutorBiz.class);
        executorBizRepository.put(cacheKey, executorBiz);
        if (executorBizRepository.size() > EXECUTOR_BIZ_CACHE_MAX_SIZE) {
            executorBizRepository.clear();
        }
        return executorBiz;
    }


    /**
     * 告警编排器
     */
    @Getter
    private final JobAlarmer jobAlarmer;

    /**
     * 原生完成处理器
     */
    @Getter
    private final JobCompleter jobCompleter;

    /**
     * Admin 调度器配置
     */
    private final JobSchedulerProperties jobSchedulerProperties;

    /**
     * 日报 Mapper
     */
    @Getter
    private final JobDailyReportMapper jobDailyReportMapper;

    /**
     * 执行记录 Mapper
     */
    @Getter
    private final JobExecutionMapper jobExecutionMapper;

    /**
     * 执行器 Mapper
     */
    @Getter
    private final JobExecutorMapper jobExecutorMapper;

    /**
     * 调度锁 Mapper
     */
    @Getter
    private final JobLockMapper jobLockMapper;

    /**
     * 注册节点 Mapper
     */
    @Getter
    private final JobRegistryMapper jobRegistryMapper;

    /**
     * 任务 Mapper
     */
    @Getter
    private final JobTaskMapper jobTaskMapper;

    /**
     * 原生派发器
     */
    @Getter
    private final JobTriggerManager jobTrigger;

    /**
     * 事务管理器，与普通 MyBatis 任务 Mapper 共用数据源
     */
    @Getter
    private final PlatformTransactionManager transactionManager;

    /**
     * 读取调用 Executor 的超时秒数
     *
     * @return {@code int} 超时秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public int getTimeout() {
        return jobSchedulerProperties.timeout();
    }

    /**
     * 读取快速触发池上限
     *
     * @return {@code int} 不低于 200 的快速池上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public int getTriggerPoolFastMax() {
        return Math.max(jobSchedulerProperties.triggerPoolFastMax(), 200);
    }

    /**
     * 读取慢速触发池上限
     *
     * @return {@code int} 不低于 100 的慢速池上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public int getTriggerPoolSlowMax() {
        return Math.max(jobSchedulerProperties.triggerPoolSlowMax(), 100);
    }

    /**
     * 读取每轮预读批量
     *
     * @return {@code int} 50 至 500 之间的批量值，无效配置返回 100
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public int getScheduleBatchSize() {
        if (!(jobSchedulerProperties.scheduleBatchSize() >= 50 && jobSchedulerProperties.scheduleBatchSize() <= 500)) {
            return 100;
        }
        return jobSchedulerProperties.scheduleBatchSize();
    }

    /**
     * 读取执行记录保留天数
     *
     * @return {@code int} 保留天数，小于 3 时返回 -1 关闭清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public int getLogRetentionDays() {
        if (jobSchedulerProperties.logRetentionDays() < 3) {
            // 原生要求至少保留三天，否则关闭数据库日志清理
            return -1;
        }
        return jobSchedulerProperties.logRetentionDays();
    }

}
