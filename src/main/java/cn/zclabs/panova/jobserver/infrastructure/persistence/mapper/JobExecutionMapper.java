/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutionStatus;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 执行记录的普通 MyBatis Mapper，沿用 XXL-JOB 3.5.0 的 SQL 语义
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Mapper
public interface JobExecutionMapper {

    /**
     * 按历史分组、任务、触发时间和状态筛选执行记录并分页
     *
     * @param page             项目统一分页对象
     * @param jobGroup         执行器分组标识
     * @param jobId            任务标识
     * @param triggerTimeStart 触发起点
     * @param triggerTimeEnd   触发终点
     * @param logStatus        执行状态
     * @return {@link IPage} 当前页的执行记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    IPage<JobExecutionDO> selectPage(
        @Param("page") IPage<JobExecutionDO> page,
        @Param("jobGroup") int jobGroup,
        @Param("jobId") int jobId,
        @Param("triggerTimeStart") Date triggerTimeStart,
        @Param("triggerTimeEnd") Date triggerTimeEnd,
        @Param("logStatus") JobExecutionStatus logStatus);


    /**
     * 按执行记录主键读取历史结果
     *
     * @param id 记录主键
     * @return {@link JobExecutionDO} 执行记录，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecutionDO selectById(@Param("id") long id);

    /**
     * 在完成事务中锁定日志行，协调回调、补偿和人工终止
     *
     * @param id 执行记录主键
     * @return {@link JobExecutionDO} 已锁定记录，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecutionDO selectByIdForUpdate(@Param("id") long id);

    /**
     * 读取执行记录实际关联的历史分组，保留已删除分组的筛选入口
     *
     * @param groupIds 授权分组范围，null 表示全部，空列表表示无授权分组
     * @return {@link List} 去重且按 ID 排序的历史分组标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<Integer> selectHistoricalGroupIds(@Param("groupIds") List<Integer> groupIds);

    /**
     * 新增执行记录并回填数据库主键
     *
     * @param xxlJobLog 执行记录
     * @return {@code long} 插入行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    long insert(JobExecutionDO xxlJobLog);

    /**
     * 回写本次触发时间、结果码和说明
     *
     * @param xxlJobLog 执行记录
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateTriggerInfo(JobExecutionDO xxlJobLog);

    /**
     * 仅对尚未完成的记录回写处理时间、结果码和说明，执行成功时同时标记为无需告警
     *
     * @param xxlJobLog 执行记录
     * @return {@code int} 更新行数，零表示记录已完成或不存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateHandleInfo(JobExecutionDO xxlJobLog);

    /**
     * 在处理说明末尾追加内容，用于记录完成事务提交后才确定的子任务派发结果
     *
     * @param id      执行记录主键
     * @param message 追加的说明
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int updateHandleMsgAppend(@Param("id") long id, @Param("message") String message);

    /**
     * 删除指定任务关联的执行记录
     *
     * @param jobId 任务标识
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int deleteByJobId(@Param("jobId") int jobId);

    /**
     * 聚合指定时间范围内的触发、运行和成功次数
     *
     * @param from 统计起点
     * @param to   统计终点
     * @return {@link Map} 原生日报计数字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    Map<String, Object> selectLogReport(@Param("from") Date from, @Param("to") Date to);

    /**
     * 按历史分组与任务选取一批待清理记录，并排除需保留的最新记录
     *
     * @param jobGroup        执行器分组标识
     * @param jobId           任务标识
     * @param clearBeforeTime 清理截止时间
     * @param clearBeforeNum  保留条数
     * @param pagesize        每页数量
     * @return {@link List} 待清理执行记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    List<Long> selectClearLogIds(
        @Param("jobGroup") int jobGroup,
        @Param("jobId") int jobId,
        @Param("clearBeforeTime") Date clearBeforeTime,
        @Param("clearBeforeNum") int clearBeforeNum,
        @Param("pagesize") int pagesize);

    /**
     * 批量删除指定 ID 的执行记录
     *
     * @param logIds 日志标识列表
     * @return {@code int} 删除行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    int deleteByIds(@Param("logIds") List<Long> logIds);

    /**
     * 读取尚未处理告警的失败执行记录 ID
     *
     * @param pagesize 每页数量
     * @return {@link List} 待处理失败记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<Long> selectFailJobLogIds(@Param("pagesize") int pagesize);

    /**
     * 只在告警状态仍等于旧值时更新状态
     *
     * @param logId          执行记录标识
     * @param oldAlarmStatus 原告警状态
     * @param newAlarmStatus 目标告警状态
     * @return {@code int} 更新行数，零表示状态已变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    int updateAlarmStatus(
        @Param("logId") long logId,
        @Param("oldAlarmStatus") int oldAlarmStatus,
        @Param("newAlarmStatus") int newAlarmStatus);

    /**
     * 读取已触发未完成、超过截止时间且执行器已离线的记录 ID
     *
     * @param losedTime 丢失判定截止时间
     * @return {@link List} 结果丢失的执行记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    List<Long> selectLostJobIds(@Param("losedTime") Date losedTime);

}
