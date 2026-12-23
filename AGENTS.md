# panova-job-server

独立任务调度中心（GPL-3.0）。改前用 `git status`、`git diff`、`git diff --cached` 核对并保留已有改动。提交时用简体中文 `type(scope): 描述`。严禁提交 `.env/.env.local`、`.env/.env.prod`。

## 服务边界

- 使用独立数据库 `panova_job`。不依赖 `panova-boot`，不共用数据库。只通过 `/job/management/**`、`/job-admin/api/**` 和告警回调交换 HTTP JSON。保持 `controller → application → domain ← infrastructure` 分层，Guard 只读且不开事务。
- `xxl_job_*` 表使用数据库自增主键，部分由 XML 插入。没有逻辑删除列，禁止启用全局 `assign_id` 或逻辑删除。
- 新增或重构调度算法和模型时核实来源。原创代码用 ZCLabs GPL-3.0 头和 `@author payne.zhuang`。衍生自 XXL-JOB 3.5.0 Admin 的代码保留 xuxueli 版权和 `@author xuxueli, payne.zhuang`。参照同包文件，不附邮箱。

## 检查

- 协议变更验证对应调用方和鉴权失败场景。新增环境变量同步 `.env/.env.example`、`README.md` 和 `README.en.md`，由 `JobServerContractGuardTest` 校验。
- 在本仓运行 `./gradlew check`（含测试、ArchUnit、Checkstyle、Spotless、Javadoc）。打包用 `./gradlew bootJar`。本地启动用 `./gradlew bootRun`，工作目录固定为仓库根，读取 `.env/.env.local`。
