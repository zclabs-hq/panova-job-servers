/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 任务配置的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Mapper
public interface JobTaskMapper {

    /**
     * 按分组、状态、名称、Handler 和负责人筛选任务，按 ID 倒序分页
     *
     * @param page            项目统一分页对象
     * @param jobGroup        执行器分组标识
     * @param triggerStatus   调度状态
     * @param name            任务名称
     * @param executorHandler Handler 名称
     * @param author          负责人
     * @return {@link IPage} 当前页的任务记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    IPage<JobTaskDO> selectPage(
        @Param("page") IPage<JobTaskDO> page,
        @Param("jobGroup") int jobGroup,
        @Param("triggerStatus") int triggerStatus,
        @Param("name") String name,
        @Param("executorHandler") String executorHandler,
        @Param("author") String author);

    /**
     * 统计任务分页筛选条件的命中数量
     *
     * @param jobGroup        执行器分组标识
     * @param triggerStatus   调度状态
     * @param name            任务名称
     * @param executorHandler Handler 名称
     * @param author          负责人
     * @return {@code int} 命中任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int selectPageCount(
        @Param("jobGroup") int jobGroup,
        @Param("triggerStatus") int triggerStatus,
        @Param("name") String name,
        @Param("executorHandler") String executorHandler,
        @Param("author") String author);

    /**
     * 新增任务配置并回填数据库主键
     *
     * @param info 任务配置
     * @return {@code int} 插入行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int insert(JobTaskDO info);

    /**
     * 按任务主键读取配置
     *
     * @param id 记录主键
     * @return {@link JobTaskDO} 任务配置，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobTaskDO selectById(@Param("id") int id);

    /**
     * 按主键更新任务配置，配置变化时同步更新下次触发时间并递增版本号和调度版本
     *
     * @param task       任务配置
     * @param reschedule 调度配置是否变化，为 true 时同步更新下次触发时间并递增调度版本
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateConfiguration(@Param("task") JobTaskDO task, @Param("reschedule") boolean reschedule);

    /**
     * 按版本号更新当前源码和更新时间并递增版本号，不递增调度版本
     *
     * @param task 当前源码
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateCode(JobTaskDO task);

    /**
     * 按原状态和版本号更新启停状态与调度时间，不改任务配置和源码
     *
     * @param task           调度状态
     * @param expectedStatus 预期的当前调度状态
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateTriggerState(@Param("task") JobTaskDO task, @Param("expectedStatus") int expectedStatus);

    /**
     * 按任务主键和版本号删除任务
     *
     * @param id      记录主键
     * @param version 任务版本号
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int deleteById(@Param("id") int id, @Param("version") int version);

    /**
     * 读取指定执行器分组下的全部任务
     *
     * @param jobGroup 执行器分组标识
     * @return {@link List} 该分组的任务列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<JobTaskDO> selectListByGroup(@Param("jobGroup") int jobGroup);

    /**
     * 统计全部任务数量
     *
     * @return {@code int} 任务总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int selectAllCount();

    /**
     * 按下次触发时间预读仍启用的任务，按 ID 升序限制批量
     *
     * @param maxNextTime 预读截止 epoch 毫秒
     * @param pagesize    本轮预读上限
     * @return {@link List} 本轮待调度任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<JobTaskDO> selectScheduleJobs(@Param("maxNextTime") long maxNextTime, @Param("pagesize") int pagesize);

    /**
     * 按主键查询时间环派发前需复核的调度状态
     *
     * @param id 任务主键
     * @return {@link JobTaskDO} 仅包含状态、调度版本与过期策略，不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    JobTaskDO selectScheduleStateById(@Param("id") int id);

    /**
     * 按运行状态、原触发时间和调度版本回写扫描结果，不校验配置版本号
     *
     * @param param 条件更新参数
     * @return {@code int} 更新行数，返回 1 表示本条任务可在事务提交后派发
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int updateScheduleConditional(JobScheduleUpdateParam param);

}
