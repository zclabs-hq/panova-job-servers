-- ============================================================
-- Panova Job Server V1.0.0_2 - 任务调度初始数据
-- 调度锁、默认执行器组、内置系统与审批定时任务
-- ============================================================

-- ------------------------------------------------------------
-- 1. 调度锁与默认执行器组
-- ------------------------------------------------------------
INSERT INTO public.xxl_job_lock (lock_name)
SELECT 'schedule_lock'
WHERE NOT EXISTS (SELECT 1 FROM public.xxl_job_lock WHERE lock_name = 'schedule_lock');

INSERT INTO public.xxl_job_group (app_name, name, address_type, address_list, update_time)
SELECT 'panova-boot-executor', 'Panova Boot', 0, NULL, CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Shanghai'
WHERE NOT EXISTS (SELECT 1 FROM public.xxl_job_group WHERE app_name = 'panova-boot-executor');

-- ------------------------------------------------------------
-- 2. 内置调度任务（系统、日志分区、审批流程）
--     内置任务默认停用，由管理端确认执行器与任务配置后按需启用
-- ------------------------------------------------------------
INSERT INTO public.xxl_job_info (
    job_group, name, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy,
    executor_handler, executor_param, executor_block_strategy, executor_timeout,
    executor_fail_retry_count, glue_type, glue_source, glue_remark, glue_updatetime,
    child_jobid, trigger_status, trigger_last_time, trigger_next_time
)
SELECT group_row.id, seed.name,
       CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Shanghai', CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Shanghai',
       'Panova', '', 'CRON', seed.schedule_conf, 'DO_NOTHING', 'FIRST', seed.executor_handler,
       '', seed.block_strategy, 0, 0, 'BEAN', '', 'GLUE代码初始化', CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Shanghai',
       '', seed.trigger_status, 0, 0
FROM public.xxl_job_group AS group_row
CROSS JOIN (VALUES
    ('panovaImpersonationSessionExpiration', '0 */5 * * * ?', '清理过期代入会话', 'SERIAL_EXECUTION', 0),
    ('panovaLoginSessionExpiration', '0 */5 * * * ?', '清理过期登录会话', 'SERIAL_EXECUTION', 0),
    ('panovaTenantExpiration', '0 0 1 * * ?', '处理到期租户', 'SERIAL_EXECUTION', 0),
    ('panovaLogPartitionCreation', '0 0 1 * * ?', '创建日志分区', 'SERIAL_EXECUTION', 0),
    ('panovaLogPartitionCleanup', '0 0 2 * * ?', '清理日志分区', 'SERIAL_EXECUTION', 0),
    ('panovaPasswordExpiryRemind', '0 0 9 * * ?', '密码到期提醒', 'SERIAL_EXECUTION', 0),
    ('panovaMessageDispatch', '0 * * * * ?', '消息调度', 'DISCARD_LATER', 0),
    ('panovaMessageCleanup', '0 30 2 * * ?', '清理消息明细', 'SERIAL_EXECUTION', 0),
    ('panovaTaskCleanup', '0 */5 * * * ?', '清理后台任务', 'SERIAL_EXECUTION', 0),
    ('panovaTenantExpiryRemind', '0 0 9 * * ?', '租户到期提醒', 'SERIAL_EXECUTION', 0),
    ('panovaTenantUsageCleanup', '0 40 2 * * ?', '清理租户用量', 'SERIAL_EXECUTION', 0),
    ('panovaWorkflowHttpDispatch', '0 * * * * ?', '流程 HTTP 调用补发', 'DISCARD_LATER', 0),
    ('panovaWorkflowTimeoutScan', '0 * * * * ?', '审批任务超时扫描', 'DISCARD_LATER', 0)
) AS seed(executor_handler, schedule_conf, name, block_strategy, trigger_status)
WHERE group_row.app_name = 'panova-boot-executor'
  AND NOT EXISTS (
      SELECT 1 FROM public.xxl_job_info existing
      WHERE existing.job_group = group_row.id
        AND existing.executor_handler = seed.executor_handler
  );
