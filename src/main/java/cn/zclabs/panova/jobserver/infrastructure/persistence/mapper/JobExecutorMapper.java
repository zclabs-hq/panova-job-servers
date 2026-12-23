/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 执行器分组的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Mapper
public interface JobExecutorMapper {

    /**
     * 按授权 ID 查询现存执行器分组
     *
     * @param groupIds 明确授权 ID，null 表示全部，空列表不返回分组
     * @return {@link IPage} 按应用名称、执行器名称和 ID 排序的分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    List<JobExecutorDO> selectByIds(@Param("groupIds") List<Integer> groupIds);

    /**
     * 按自动注册或手动地址类型读取执行器分组
     *
     * @param addressType 地址来源
     * @return {@link List} 符合地址类型的分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    List<JobExecutorDO> selectByAddressType(@Param("addressType") int addressType);

    /**
     * 新增执行器分组并回填数据库主键
     *
     * @param xxlJobGroup 执行器分组
     * @return {@code int} 插入行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int insert(JobExecutorDO xxlJobGroup);

    /**
     * 按主键和版本号更新执行器名称、地址配置和令牌并递增版本，应用名创建后不可修改
     *
     * @param xxlJobGroup 执行器分组
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int update(JobExecutorDO xxlJobGroup);

    /**
     * 为尚未设置令牌的执行器分组写入令牌，已设置的令牌保持不变
     *
     * @param accessToken 待写入的令牌
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int updateBlankAccessToken(@Param("accessToken") String accessToken);

    /**
     * 仅刷新仍处于自动模式且应用名未变的注册地址，避免覆盖管理员配置
     *
     * @param id          执行器分组标识
     * @param appName     本轮扫描读取的应用名
     * @param addressList 在线地址列表
     * @param updateTime  本轮刷新时间
     * @return {@code int} 更新行数，零表示分组配置已改变或地址未变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int updateAutomaticAddress(@Param("id") int id, @Param("appName") String appName,
                               @Param("addressList") String addressList, @Param("updateTime") Date updateTime);

    /**
     * 按主键和预期版本删除执行器分组
     *
     * @param id      记录主键
     * @param version 预期版本号
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int deleteById(@Param("id") int id, @Param("version") int version);

    /**
     * 按主键读取执行器分组
     *
     * @param id 记录主键
     * @return {@link JobExecutorDO} 执行器分组，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutorDO selectById(@Param("id") int id);

    /**
     * 按应用名读取执行器分组，应用名唯一
     *
     * @param appName 执行器应用名称
     * @return {@link JobExecutorDO} 执行器分组，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutorDO selectByAppName(@Param("appName") String appName);

    /**
     * 按应用名称和执行器名称筛选执行器分组并分页
     *
     * @param page    项目统一分页对象
     * @param appName 执行器应用名称
     * @param name    执行器名称
     * @return {@link List} 当前页的执行器分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    IPage<JobExecutorDO> selectPage(
        @Param("page") IPage<JobExecutorDO> page,
        @Param("appName") String appName,
        @Param("name") String name);

    /**
     * 统计执行器分组分页筛选条件的命中数量
     *
     * @param appName 执行器应用名称
     * @param name    执行器名称
     * @return {@code int} 命中分组数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    int selectPageCount(
        @Param("appName") String appName,
        @Param("name") String name);

}
