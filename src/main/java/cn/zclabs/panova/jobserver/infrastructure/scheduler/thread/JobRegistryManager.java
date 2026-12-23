/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.thread;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutorAddressMode;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobRegistryDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import com.xxl.job.core.constant.Const;
import com.xxl.job.core.constant.RegistTypeEnum;
import com.xxl.job.core.openapi.admin.dto.RegistryRequest;
import com.xxl.tool.concurrent.CyclicThread;
import com.xxl.tool.core.StringTool;
import com.xxl.tool.response.Response;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 接收 Executor 注册变更并维护自动发现的在线地址
 *
 * @author xuxueli 2016-10-02 19:10:24
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
public class JobRegistryManager {

    /**
     * 注册与注销请求使用的原生线程池
     */
    private ThreadPoolExecutor registryOrRemoveThreadPool = null;

    /**
     * 在线节点监控线程
     */
    private CyclicThread registryMonitorThread;

    /**
     * 按应用名索引的执行器分组缓存，协议请求鉴权只读缓存，不逐次查库
     */
    private volatile Map<String, JobExecutorDO> appNameToGroupCache = new ConcurrentHashMap<>();

    /**
     * 按分组 ID 索引的执行器分组缓存
     */
    private volatile Map<Integer, JobExecutorDO> idToGroupCache = new ConcurrentHashMap<>();

    /**
     * 启动注册变更池与在线节点监控
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void start() {

        // 1. 注册变更池保留原生队列与调用线程回退策略
        // checkstyle-allow threadDiscipline XXL-JOB 原生注册变更池，由调度器生命周期启停
        registryOrRemoveThreadPool = new ThreadPoolExecutor(
            2,
            10,
            30L,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(2000),
            // checkstyle-allow threadDiscipline 注册变更池的线程工厂
            r -> new Thread(r, "xxl-job, admin JobRegistryMonitorHelper-registryOrRemoveThreadPool-" + r.hashCode()),
            (r, _) -> {
                r.run();
                log.warn(">>>>>>>>>>> xxl-job, registry or remove too fast, match threadpool rejected handler(run now).");
            });

        // 2. 启动前先同步加载分组缓存，避免执行器首次注册时因缓存为空被拒绝
        JobDataScopeHolder.runUnscoped(this::refreshGroupCache);

        // 3. 周期性检查已注册节点，并刷新协议鉴权使用的分组缓存
        registryMonitorThread = new CyclicThread("JobRegistryHelper#registryMonitorThread", true, new JobSchedulerTask(() -> {
            // 对自动地址模式的执行器汇总在线节点
            List<JobExecutorDO> groupList = JobSchedulerLifecycle.getInstance().getJobExecutorMapper()
                .selectByAddressType(JobExecutorAddressMode.AUTOMATIC.getNativeValue());
            if (ObjectUtils.isNotEmpty(groupList)) {

                // 先移除超时心跳
                List<Long> ids = JobSchedulerLifecycle.getInstance().getJobRegistryMapper()
                    .selectDead(Const.DEAD_TIMEOUT, new Date());
                if (ObjectUtils.isNotEmpty(ids)) {
                    JobSchedulerLifecycle.getInstance().getJobRegistryMapper().deleteDead(ids);
                }

                // 再读取在线节点地址
                HashMap<String, List<String>> appAddressMap = new HashMap<>();
                List<JobRegistryDO> list = JobSchedulerLifecycle.getInstance().getJobRegistryMapper()
                    .selectAll(Const.DEAD_TIMEOUT, new Date());
                if (list != null) {
                    for (JobRegistryDO item : list) {
                        if (RegistTypeEnum.EXECUTOR.name().equals(item.getRegistryGroup())) {
                            String appName = item.getRegistryKey();
                            List<String> registryList = appAddressMap.get(appName);
                            if (registryList == null) {
                                registryList = new ArrayList<>();
                            }

                            if (!registryList.contains(item.getRegistryValue())) {
                                registryList.add(item.getRegistryValue());
                            }
                            appAddressMap.put(appName, registryList);
                        }
                    }
                }

                // 最后回写执行器分组的地址列表
                for (JobExecutorDO group : groupList) {
                    List<String> registryList = appAddressMap.get(group.getAppName());
                    String addressListStr = null;
                    if (ObjectUtils.isNotEmpty(registryList)) {
                        Collections.sort(registryList);
                        StringBuilder addressListSB = new StringBuilder();
                        for (String item : registryList) {
                            addressListSB.append(item).append(Chars.COMMA);
                        }
                        addressListStr = addressListSB.toString();
                        addressListStr = addressListStr.substring(0, addressListStr.length() - 1);
                    }
                    // 心跳由注册表维护，分组地址未变化时保留原更新时间
                    if (!Objects.equals(group.getAddressList(), addressListStr)) {
                        JobSchedulerLifecycle.getInstance().getJobExecutorMapper().updateAutomaticAddress(
                            group.getId(), group.getAppName(), addressListStr, new Date());
                    }
                }
            }

            // 地址回写后刷新分组缓存，令牌修改最迟一个心跳周期生效
            refreshGroupCache();
        }), Const.BEAT_TIMEOUT * 1000L, true);
        registryMonitorThread.start();
    }


    /**
     * 停止注册线程池与在线节点监控
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void stop() {

        // 1. 先停止注册变更线程池
        registryOrRemoveThreadPool.shutdownNow();

        // 2. 再停止在线节点监控
        registryMonitorThread.stop();
    }


    /**
     * 接收 Executor 注册并更新节点心跳
     *
     * @param registryParam 注册请求
     * @return {@link Response} 注册结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public Response<String> registry(RegistryRequest registryParam) {

        // 1. 校验官方注册请求字段
        if (StringTool.isBlank(registryParam.getRegistryGroup())
            || StringTool.isBlank(registryParam.getRegistryKey())
            || StringTool.isBlank(registryParam.getRegistryValue())) {
            return Response.ofFail("Illegal Argument.");
        }

        // 2. 保持原生异步写入路径，注册节点与任务表分开维护，不改写任务配置
        registryOrRemoveThreadPool.execute(new JobSchedulerTask(() -> JobSchedulerLifecycle.getInstance()
            .getJobRegistryMapper()
            .insertOrUpdate(registryParam.getRegistryGroup(), registryParam.getRegistryKey(),
                registryParam.getRegistryValue(), new Date())));

        return Response.ofSuccess();
    }

    /**
     * 接收 Executor 注销并移除节点
     *
     * @param registryParam 注销请求
     * @return {@link Response} 注销结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public Response<String> registryRemove(RegistryRequest registryParam) {

        // 1. 校验官方注册请求字段
        if (StringTool.isBlank(registryParam.getRegistryGroup())
            || StringTool.isBlank(registryParam.getRegistryKey())
            || StringTool.isBlank(registryParam.getRegistryValue())) {
            return Response.ofFail("Illegal Argument.");
        }

        // 2. 保持原生异步写入路径，注册节点与任务表分开维护，不改写任务配置
        registryOrRemoveThreadPool.execute(new JobSchedulerTask(() -> JobSchedulerLifecycle.getInstance()
            .getJobRegistryMapper()
            .deleteRegistry(registryParam.getRegistryGroup(), registryParam.getRegistryKey(),
                registryParam.getRegistryValue())));

        return Response.ofSuccess();
    }

    /**
     * 按分组 ID 读取缓存中的执行器分组
     *
     * @param jobGroup 执行器分组 ID
     * @return {@link JobExecutorDO} 缓存中的分组，不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobExecutorDO load(int jobGroup) {
        return idToGroupCache.get(jobGroup);
    }

    /**
     * 按应用名读取缓存中的执行器分组，供协议请求校验令牌
     *
     * @param appName 执行器应用名称
     * @return {@link JobExecutorDO} 缓存中的分组，不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobExecutorDO loadByAppName(String appName) {
        return appName == null ? null : appNameToGroupCache.get(appName);
    }

    /**
     * 全量重建执行器分组缓存；缓存含通信令牌，日志只输出分组数量
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void refreshGroupCache() {
        List<JobExecutorDO> groups = JobSchedulerLifecycle.getInstance().getJobExecutorMapper().selectByIds(null);
        Map<String, JobExecutorDO> appNameToGroup = new ConcurrentHashMap<>();
        Map<Integer, JobExecutorDO> idToGroup = new ConcurrentHashMap<>();
        if (groups != null) {
            for (JobExecutorDO group : groups) {
                appNameToGroup.put(group.getAppName(), group);
                idToGroup.put(group.getId(), group);
            }
        }
        appNameToGroupCache = appNameToGroup;
        idToGroupCache = idToGroup;
        log.trace("刷新执行器分组缓存完成，size={}", idToGroup.size());
    }
}
