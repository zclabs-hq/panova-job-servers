/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route.strategy;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.route.ExecutorRouter;
import com.xxl.job.core.openapi.executor.dto.TriggerRequest;
import com.xxl.tool.response.Response;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 按任务 ID 在一致性哈希环上选择执行器
 * 每个执行器建立多个虚拟节点，使任务分布更均匀
 * 执行器列表不变时，同一任务会选中同一执行器
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
public class ExecutorRouteConsistentHash extends ExecutorRouter {

    /**
     * 每个执行器在哈希环上的虚拟节点数
     */
    private static final int VIRTUAL_NODE_NUM = 100;

    /**
     * 用 MD5 摘要计算无符号 32 位哈希环位置
     *
     * @param key 任务 ID 文本或执行器虚拟节点名称
     * @return {@code long} 一致性哈希环位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private static long hash(String key) {

        // 计算输入文本的 MD5 摘要
        MessageDigest md5;
        try {
            md5 = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("MD5 not supported", e);
        }
        md5.reset();
        byte[] keyBytes;
        keyBytes = key.getBytes(StandardCharsets.UTF_8);

        md5.update(keyBytes);
        byte[] digest = md5.digest();

        // 取摘要前四个字节组成 32 位哈希值
        long hashCode = ((long) (digest[3] & 0xFF) << 24)
            | ((long) (digest[2] & 0xFF) << 16)
            | ((long) (digest[1] & 0xFF) << 8)
            | (digest[0] & 0xFF);

        return hashCode & 0xffffffffL;
    }

    /**
     * 根据任务 ID 选择哈希环上的执行器地址
     *
     * @param jobId       任务 ID
     * @param addressList 候选执行器地址，不能为空
     * @return {@link String} 选中的执行器地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public String hashJob(int jobId, List<String> addressList) {

        // 1. 为每个执行器建立虚拟节点，并按哈希值排列
        TreeMap<Long, String> addressRing = new TreeMap<>();
        for (String address : addressList) {
            for (int i = 0; i < VIRTUAL_NODE_NUM; i++) {
                long addressHash = hash("SHARD-" + address + "-NODE-" + i);
                addressRing.put(addressHash, address);
            }
        }

        // 2. 计算当前任务在哈希环上的位置
        long jobHash = hash(String.valueOf(jobId));

        // 3. 选择位置不小于当前任务的第一个虚拟节点
        Map.Entry<Long, String> ceilingEntry = addressRing.ceilingEntry(jobHash);
        if (ceilingEntry != null) {
            return ceilingEntry.getValue();
        }

        // 4. 超过最后一个虚拟节点时，绕回哈希环的第一个节点
        return addressRing.firstEntry().getValue();
    }

    @Override
    public Response<String> route(TriggerRequest triggerParam, JobExecutorDO group) {
        List<String> addressList = group.getRegistryList();
        String address = hashJob(triggerParam.getJobId(), addressList);
        return Response.ofSuccess(address);
    }

}
