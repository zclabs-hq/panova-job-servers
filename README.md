<div align="center">
  <img src="docs/assets/logo.svg" alt="Panova Job Server Logo" width="68" height="68" />
  <h1>Panova Job Server</h1>
  <p>Panova 平台可选的独立分布式任务调度中心服务，基于 Java 25、Spring Boot 4.2 与 XXL-JOB 构建。</p>
  <p><strong>简体中文</strong> | <a href="README.en.md">English</a></p>
  <p>
    <img src="https://img.shields.io/badge/Version-1.0.0--alpha.1-2563EB?style=flat" alt="Version 1.0.0-alpha.1" />
    <img src="https://img.shields.io/badge/Java-25-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 25" />
    <img src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 4.2" />
    <img src="https://img.shields.io/badge/PostgreSQL-18%2B-4169E1?style=flat&logo=postgresql&logoColor=white" alt="PostgreSQL 18+" />
    <img src="https://img.shields.io/badge/XXL--JOB-3.5-0EA5E9?style=flat" alt="XXL-JOB 3.5" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-16A34A?style=flat" alt="License GPL-3.0" /></a>
  </p>
  <p>
    <a href="https://panova.zclabs.dev">官网</a> ·
    <a href="https://panova.zclabs.dev/docs/deploy/job-server">部署指南</a> ·
    <a href="https://panova.zclabs.dev/docs/config/jobs">调度配置</a>
  </p>
</div>

`panova-job-server` 是 Panova 平台的可选独立任务调度中心服务，基于 [XXL-JOB](https://github.com/xuxueli/xxl-job)（3.5）构建，负责调度扫描、时间轮触发、分布式调度锁（`xxl_job_lock`）、执行器路由、失败重试、日志清理、执行器 OpenAPI（`/job-admin/api/**`）以及故障告警回调。

当前预览版为 `1.0.0-alpha.1`，对应发布包 `panova-job-server-1.0.0-alpha.1.jar`。生产部署的建库、JAR 与 Docker Compose 启动方式及首次任务验证，见[部署任务调度中心](https://panova.zclabs.dev/docs/deploy/job-server)与[任务调度配置](https://panova.zclabs.dev/docs/config/jobs)。

## 界面预览

### 任务调度管理控制台

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/jobs-schedule-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/jobs-schedule-light.webp" />
  <img alt="Panova 任务调度管理控制台预览" src="docs/assets/jobs-schedule-light.webp" width="100%" />
</picture>

## 许可证与隔离边界

- 本仓库按 **GNU General Public License v3.0 (GPL-3.0)** 许可分发，详见 [LICENSE](LICENSE) 与 [third-party/xxl-job-admin](third-party/xxl-job-admin/) 上游声明。
- 本仓库与主应用仓库 `panova-boot` 完全解耦，**零依赖 `panova-boot` 任何模块**，双方仅作为独立进程通过 HTTP JSON 协议跨网络通信。
- 如果你的部署不需要 XXL-JOB 调度中心，可直接关闭 `panova-boot` 的 `panova.plugins.job-bridge.enabled=false` 而不部署本服务，使主仓库 `panova-boot` 保持纯粹的 Panova Source License 1.0（PSL-1.0）边界、零 GPL-3.0 依赖。
- 若使用、修改或对外分发 `panova-job-server`，请遵守 GPL-3.0 许可证的源码披露与传递条款。

## 环境与数据库准备

- 运行环境：Java 25+、PostgreSQL 18+
- 创建独立调度数据库（默认库名 `panova_job`，切勿与 `panova-boot` 主库混库）：

```sql
CREATE DATABASE panova_job;
```

服务首次启动时通过 Flyway（`classpath:db/migration`）自动初始化 7 张 `xxl_job_*` 表结构，并写入默认调度锁 `schedule_lock`、默认执行器分组 `panova-boot-executor` 以及 13 个默认停用的内置业务任务。

## 环境变量配置

本地开发默认从当前进程工作目录读取 `.env/.env.local`（可从 [.env/.env.example](.env/.env.example) 复制并填写）；使用 `./gradlew bootRun` 启动时构建脚本已固定工作目录为当前仓库根目录。若在 IDEA 中把本项目关联打开在其他工程窗口下，请将 `PanovaJobServerApplication` 运行配置的 Working Directory 设为 `$MODULE_WORKING_DIR$`（否则可能读错工作目录并将 `panova-job-data/logs/` 写入外层目录）。生产环境通过系统环境变量或工作目录下的 `.env/.env.prod` 提供。

| 变量名 | 默认值 | 说明 |
|---|---|---|
| `SERVER_PORT` | `8090` | 调度中心 HTTP 监听端口 |
| `PANOVA_LOG_PATH` | `./panova-job-data/logs` | 调度中心运行日志输出目录 |
| `PANOVA_JOB_DB_HOST` | `localhost` | 调度库 PostgreSQL 主机 |
| `PANOVA_JOB_DB_PORT` | `5432` | 调度库 PostgreSQL 端口 |
| `PANOVA_JOB_DB_NAME` | `panova_job` | 独立调度数据库名 |
| `PANOVA_JOB_DB_USERNAME` | `postgres` | 调度库用户名 |
| `PANOVA_JOB_DB_PASSWORD` | 空 | 调度库密码 |
| `PANOVA_JOB_INTERNAL_TOKEN` | 空（联调必填） | 与 `panova-boot`（`job-bridge`）共享的内网调用密钥，经 `X-Panova-Job-Internal-Token` 校验 |
| `PANOVA_JOB_ACCESS_TOKEN` | 空（联调必填） | 与执行器或 OpenAPI 调用方协商的通信令牌，经 `XXL-JOB-ACCESS-TOKEN` 校验（启动时写入空令牌分组，不覆盖已有值） |
| `PANOVA_XXL_JOB_TIMEOUT` | `3` | 派发执行器的超时时间（秒） |
| `PANOVA_XXL_JOB_TRIGGER_POOL_FAST_MAX` | `300` | 快触发线程池上限 |
| `PANOVA_XXL_JOB_TRIGGER_POOL_SLOW_MAX` | `200` | 慢触发线程池上限 |
| `PANOVA_XXL_JOB_SCHEDULE_BATCH_SIZE` | `100` | 单轮扫描最大调度条数 |
| `PANOVA_XXL_JOB_SCHEDULER_LOG_RETENTION_DAYS` | `30` | 调度库执行记录保留天数 |
| `PANOVA_JOB_BRIDGE_ALARM_URL` | `http://localhost:8080/internal/job-bridge/alarm` | 任务失败时回调 `panova-boot` 消息中心的告警地址 |
| `PANOVA_JOB_BRIDGE_TIMEOUT_SECONDS` | `5` | 告警回调请求超时时间（秒） |

可使用以下命令生成高强度随机密钥（分别用于 `PANOVA_JOB_INTERNAL_TOKEN` 与 `PANOVA_JOB_ACCESS_TOKEN`）：

```bash
openssl rand -hex 32
```

## 与 panova-boot 联调步骤

1. 初始化独立数据库 `panova_job`。
2. 为 `panova-job-server` 与 `panova-boot` 配置相同的 `PANOVA_JOB_INTERNAL_TOKEN` 与 `PANOVA_JOB_ACCESS_TOKEN`。
3. 在 `panova-boot` 侧开启插件与内置无 GPL 执行器：
   - `PANOVA_JOB_BRIDGE_ENABLED=true`、`PANOVA_JOB_SERVER_URL=http://127.0.0.1:8090`、`PANOVA_JOB_INTERNAL_TOKEN=<同上>`
   - `PANOVA_JOB_EXECUTOR_ENABLED=true`、`PANOVA_JOB_ADMIN_ADDRESSES=http://127.0.0.1:8090/job-admin`、`PANOVA_JOB_ACCESS_TOKEN=<同上>`
4. 启动 `panova-job-server` 与 `panova-boot`：

```bash
# 1. 运行全量校验与测试（包含 Checkstyle、Spotless、Javadoc）
./gradlew check

# 2. 启动调度中心服务
./gradlew bootRun
```

5. 登录管理端，在未配置额外调度中心管理账号的情况下可直接通过“系统管理 → 任务调度”查看执行器 `panova-boot-executor` 自动上线并管理任务。

## 通信与安全边界

- `/job/management/**`：仅接收来自 `panova-boot` `job-bridge` 的管理代理请求，强制校验 `X-Panova-Job-Internal-Token`，并读取 JSON 正文中的 `scope` 和业务参数 `payload`，按完整范围执行与主库一致的行级数据权限过滤。
- `/job-admin/api/**`：仅面向执行器心跳（`registry`/`registryRemove`/`callback`）及合法持有执行器令牌的外部系统（`addJob`/`updateJob`/`removeJob`/`startJob`/`stopJob`/`triggerJob`），通过 `XXL-JOB-APPNAME` + `XXL-JOB-ACCESS-TOKEN` 鉴权。
- 调度失败告警通过 `POST {PANOVA_JOB_BRIDGE_ALARM_URL}` 携带 `X-Panova-Job-Internal-Token` 回调 `panova-boot`，由主应用 `SysMessageApi` 通过 `job.task.failed` 模板发信。

## 开发约束

项目结构、SPDX 文件头与 Checkstyle / Spotless 规范见 [AGENTS.md](AGENTS.md)，构建依赖版本声明见 [gradle/libs.versions.toml](gradle/libs.versions.toml)。
