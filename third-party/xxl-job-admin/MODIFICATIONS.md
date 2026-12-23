# 本地修改

## 当前结构（独立 GPL-3.0 服务 `panova-job-server`）

- 调度引擎与管理逻辑已从主应用完全剥离到独立仓库 `panova-job-server`，根目录以 GPL-3.0 许可发布，仅依赖标准 Spring Boot 4.2、MyBatis-Plus、PostgreSQL、Flyway、MapStruct 与官方 `xxl-job-core:3.5.0`，不依赖主应用 `panova-boot` 任何模块。
- 使用 `cn.zclabs.panova.jobserver` 包名、构造器注入、泛型与完整 Javadoc，保留独立 Spotless/Checkstyle 质量门禁。
- 管理接口保留 `/job/management/**` 契约（其中 `/job/management/groups/create` 额外返回新建分组 ID 供主应用写入操作审计），全部受 `InternalTokenInterceptor`（校验 `X-Panova-Job-Internal-Token`）与 `JobDataScopeInnerInterceptor`（应用主系统在 JSON 正文 `scope` 中传递的白名单筛选规则）保护；认证、RBAC 按钮权限、登录会话、枚举契约与操作审计统一由主应用可开关插件 `job-bridge` 完成。
- 七个 XML Mapper 使用标准 `@Mapper` 与独立数据源（默认数据库 `panova_job`、`public` schema），由本服务独自的 Flyway（`V1.0.0_1__init_job_schema.sql`、`V1.0.0_2__seed_job_data.sql`）初始化调度表、调度锁、默认执行器分组和内置任务（含系统管理 9 条、日志分区 2 条、工作流 2 条共 13 条预置任务，默认均处于停用状态）。
- 保留原生调度类型、扫描窗口、重试参数、协议模型、队列容量、拒绝策略和启停顺序；原有并发状态锁、`Date` + `Asia/Shanghai` 处理、`/job-admin/api/{uri}` 协议及 OpenAPI 分组隔离均保持不变。
- `EmailJobAlarm` 改为通过内网 HTTP POST 将告警负荷发送至主应用 `job-bridge`（`/internal/job-bridge/alarm`，携带 `X-Panova-Job-Internal-Token`），由主应用消息中心按 `job.task.failed` 场景投递邮件。

## 并发与结果处理

- 回调、丢失结果补偿和人工终止共用完成事务，通过执行日志行锁和未完成条件更新竞争完成权。已有结果不再覆盖，只有完成事务成功提交后才使用事务内形成的子任务快照派发；事务回滚不派发子任务。
- 时间环在同一刻度的原子 `compute` 内追加任务，消费者摘取后的列表不再被扫描线程修改，避免任务落入脱离时间环的旧列表。
- 自动注册地址刷新只更新地址和时间，并核对当前地址模式及原应用名，不再用监控旧快照覆盖管理员刚保存的分组配置。
- LRU/LFU 状态按任务原子初始化，节点维护、选择和计数在同一任务锁内执行。已建立执行日志后出现路由异常时回写明确失败，交给现有失败监控处理。
- PostgreSQL 注册表的 BIGINT 主键统一用 Java `long`/`Long` 读取与删除，补齐死节点扫描链路的类型边界。

## 3.5.0 对齐与协议差异

- 保留执行器维度通信令牌（`xxl_job_group.access_token`）、应用名唯一且创建后不可修改、`XXL-JOB-ACCESS-TOKEN` 与 `XXL-JOB-APPNAME` 双向请求头校验、`{"callbackList": [...]}` 回调与任务管理 OpenAPI（`addJob`、`updateJob`、`removeJob`、`startJob`、`stopJob`、`triggerJob`）。
- 调度中心启动时为尚未设置令牌的分组写入 `PANOVA_JOB_ACCESS_TOKEN`，已设置令牌的分组不会被覆盖；令牌按常量时间比较。
- OpenAPI 操作只允许作用于调用方自身所属分组；更新任务保留原有分组和子任务。
- 启动时先同步加载一次分组缓存，避免主应用内置执行器首次注册时因缓存为空被拒绝。

- 执行回调逐条在数据库事务中确认，整批结果保存后才回复成功。对于确定无法接收的记录，协议码 410 的 data 是这些 ID 的 JSON 数组字符串，其余同批记录已确认。同一分组重发已完成的执行记录时，不会重复派发子任务。
