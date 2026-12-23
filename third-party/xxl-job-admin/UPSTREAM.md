# 来源

- XXL-JOB 3.5.0，提交 `3bebfc16`，来源：[XXL-JOB](https://github.com/xuxueli/xxl-job)；此前基线为 3.4.2（提交 `c2bbb46c9a3af8e2a69246728a452c606240b80e`）
- PostgreSQL 适配参考 [PR #3909](https://github.com/xuxueli/xxl-job/pull/3909)，提交 `aa4f63ac6feca8cf8d54f3b6d74eb2db2f62b4f2`
- 调度实现源自该版本 Admin 的扫描、时间轮、路由、注册、回调、告警和 Cron 代码，现位于 `src/main/java/cn/zclabs/panova/jobserver/infrastructure/scheduler`
- 七个 Mapper/XML 以同版 Admin 为基线，保留前一轮 PostgreSQL 适配；国际化文件来自同版 `i18n` 资源
- 本目录 `LICENSE`、`NOTICE` 保留上游原文件；四份来源及许可文件随模块 JAR 打包到 `META-INF/licenses/xxl-job-admin`

官方 `com.xuxueli:xxl-job-core:3.5.0` 直接使用 Maven 制品，没有修改、fork、同包覆盖或替换。Admin 迁入代码的调整见 [MODIFICATIONS.md](MODIFICATIONS.md)。原生页面、账号、XXL-SSO 和独立启动器不属于当前运行产物。
