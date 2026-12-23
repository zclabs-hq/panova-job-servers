/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobRegistryDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 在线注册节点的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Mapper
public interface JobRegistryMapper {

    /**
     * 读取心跳早于超时界线的注册节点 ID
     *
     * @param timeout 心跳超时秒数
     * @param nowTime 当前时间
     * @return {@link List} 已失联节点 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    List<Long> selectDead(@Param("timeout") int timeout, @Param("nowTime") Date nowTime);

    /**
     * 按 ID 批量删除失联注册节点
     *
     * @param ids 节点标识列表
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int deleteDead(@Param("ids") List<Long> ids);

    /**
     * 读取心跳仍在有效期内的注册节点
     *
     * @param timeout 心跳超时秒数
     * @param nowTime 当前时间
     * @return {@link List} 在线注册节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    List<JobRegistryDO> selectAll(@Param("timeout") int timeout, @Param("nowTime") Date nowTime);

    /**
     * 按注册类型、应用和地址新增节点，冲突时刷新心跳
     *
     * @param registryGroup 注册类型
     * @param registryKey   注册应用名称
     * @param registryValue 注册节点地址
     * @param updateTime    心跳更新时间
     * @return {@code int} 插入或更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int insertOrUpdate(
        @Param("registryGroup") String registryGroup,
        @Param("registryKey") String registryKey,
        @Param("registryValue") String registryValue,
        @Param("updateTime") Date updateTime);

    /**
     * 按注册类型、应用和地址移除一个节点
     *
     * @param registryGroup 注册类型
     * @param registryKey   注册应用名称
     * @param registryValue 注册节点地址
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int deleteRegistry(
        @Param("registryGroup") String registryGroup,
        @Param("registryKey") String registryKey,
        @Param("registryValue") String registryValue);

    /**
     * 移除某类注册中指定应用的全部节点
     *
     * @param registryGroup 注册类型
     * @param registryKey   注册应用名称
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int deleteByRegistryGroupAndKey(
        @Param("registryGroup") String registryGroup,
        @Param("registryKey") String registryKey);

}
