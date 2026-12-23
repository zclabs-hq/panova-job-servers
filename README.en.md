<div align="center">
  <img src="docs/assets/logo.svg" alt="Panova Job Server Logo" width="68" height="68" />
  <h1>Panova Job Server</h1>
  <p>Optional standalone distributed job scheduler for the Panova platform, built with Java 25, Spring Boot 4.2, and XXL-JOB.</p>
  <p><a href="README.md">简体中文</a> | <strong>English</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Version-1.0.0--alpha.1-2563EB?style=flat" alt="Version 1.0.0-alpha.1" />
    <img src="https://img.shields.io/badge/Java-25-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 25" />
    <img src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 4.2" />
    <img src="https://img.shields.io/badge/PostgreSQL-18%2B-4169E1?style=flat&logo=postgresql&logoColor=white" alt="PostgreSQL 18+" />
    <img src="https://img.shields.io/badge/XXL--JOB-3.5-0EA5E9?style=flat" alt="XXL-JOB 3.5" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-16A34A?style=flat" alt="License GPL-3.0" /></a>
  </p>
  <p>
    <a href="https://panova.zclabs.dev">Website</a> ·
    <a href="https://panova.zclabs.dev/docs/deploy/job-server">Deployment Guide</a> ·
    <a href="https://panova.zclabs.dev/docs/config/jobs">Job Configuration</a>
  </p>
</div>

`panova-job-server` is the optional standalone job scheduler service for the Panova platform, built on [XXL-JOB](https://github.com/xuxueli/xxl-job) (3.5). It handles schedule scanning, timing-wheel dispatching, distributed scheduler locks (`xxl_job_lock`), executor routing, failure retries, log cleanup, the executor OpenAPI (`/job-admin/api/**`), and failure alarm callbacks.

The current preview release is `1.0.0-alpha.1` (`panova-job-server-1.0.0-alpha.1.jar`). For production database setup, JAR or Docker Compose deployment, and initial task verification, see the [Job Server Deployment Guide](https://panova.zclabs.dev/docs/deploy/job-server) and [Job Configuration](https://panova.zclabs.dev/docs/config/jobs).

## Screenshots

### Task Scheduling Console

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/jobs-schedule-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/jobs-schedule-light.webp" />
  <img alt="Panova Task Scheduling Console" src="docs/assets/jobs-schedule-light.webp" width="100%" />
</picture>

## License & Isolation Boundaries

- Distributed under the **GNU General Public License v3.0 (GPL-3.0)**; see [LICENSE](LICENSE) and upstream notices under [third-party/xxl-job-admin](third-party/xxl-job-admin/).
- Completely decoupled from `panova-boot` with **zero compile or runtime dependency on any `panova-boot` module**; the two services run as separate processes communicating strictly over HTTP JSON.
- If your deployment does not need the XXL-JOB scheduler, disable `panova.plugins.job-bridge.enabled=false` in `panova-boot` and omit this service so the core backend stays cleanly under PSL-1.0 without GPL-3.0 dependencies.
- Any use, modification, or distribution of `panova-job-server` must comply with the source disclosure and notice obligations of GPL-3.0.

## Environment & Database Setup

- Runtime requirements: **Java 25+**, **PostgreSQL 18+**
- Create a dedicated scheduler database (defaults to `panova_job`; do **not** share the main `panova-boot` database):

```sql
CREATE DATABASE panova_job;
```

On first startup, Flyway (`classpath:db/migration`) initializes the 7 `xxl_job_*` tables, inserts the `schedule_lock` row, registers the default `panova-boot-executor` group, and seeds 13 built-in business tasks disabled by default.

## Environment Variables

Local development reads `.env/.env.local` from the current working directory (copy from [.env/.env.example](.env/.env.example)); `./gradlew bootRun` pins the working directory to this repository root. When linking this project inside another IntelliJ IDEA window, set the `PanovaJobServerApplication` Run Configuration Working Directory to `$MODULE_WORKING_DIR$` so `.env` and `panova-job-data/logs/` stay in this repository. Production loads environment variables from the host or `.env/.env.prod`.

| Variable | Default | Description |
|---|---|---|
| `SERVER_PORT` | `8090` | HTTP listen port for the scheduler server |
| `PANOVA_LOG_PATH` | `./panova-job-data/logs` | Output directory for scheduler runtime logs |
| `PANOVA_JOB_DB_HOST` | `localhost` | Scheduler PostgreSQL host |
| `PANOVA_JOB_DB_PORT` | `5432` | Scheduler PostgreSQL port |
| `PANOVA_JOB_DB_NAME` | `panova_job` | Dedicated scheduler database name |
| `PANOVA_JOB_DB_USERNAME` | `postgres` | Scheduler database username |
| `PANOVA_JOB_DB_PASSWORD` | empty | Scheduler database password |
| `PANOVA_JOB_INTERNAL_TOKEN` | empty (required) | Shared internal token verified via `X-Panova-Job-Internal-Token` between `panova-boot` (`job-bridge`) and the scheduler |
| `PANOVA_JOB_ACCESS_TOKEN` | empty (required) | Executor/OpenAPI token verified via `XXL-JOB-ACCESS-TOKEN` (bootstraps empty-token groups on startup without overwriting existing values) |
| `PANOVA_XXL_JOB_TIMEOUT` | `3` | Timeout in seconds when dispatching to an executor |
| `PANOVA_XXL_JOB_TRIGGER_POOL_FAST_MAX` | `300` | Maximum size of the fast trigger thread pool |
| `PANOVA_XXL_JOB_TRIGGER_POOL_SLOW_MAX` | `200` | Maximum size of the slow trigger thread pool |
| `PANOVA_XXL_JOB_SCHEDULE_BATCH_SIZE` | `100` | Maximum jobs scanned per scheduling cycle |
| `PANOVA_XXL_JOB_SCHEDULER_LOG_RETENTION_DAYS` | `30` | Retention days for scheduler execution logs |
| `PANOVA_JOB_BRIDGE_ALARM_URL` | `http://localhost:8080/internal/job-bridge/alarm` | Callback URL on `panova-boot` for failed-job alarms |
| `PANOVA_JOB_BRIDGE_TIMEOUT_SECONDS` | `5` | Timeout in seconds for alarm callbacks |

Generate strong random tokens (separately for `PANOVA_JOB_INTERNAL_TOKEN` and `PANOVA_JOB_ACCESS_TOKEN`):

```bash
openssl rand -hex 32
```

## Integration with `panova-boot`

1. Initialize the dedicated `panova_job` database.
2. Configure identical `PANOVA_JOB_INTERNAL_TOKEN` and `PANOVA_JOB_ACCESS_TOKEN` values on both `panova-job-server` and `panova-boot`.
3. Enable `job-bridge` and the built-in GPL-free executor on `panova-boot`:
   - `PANOVA_JOB_BRIDGE_ENABLED=true`, `PANOVA_JOB_SERVER_URL=http://127.0.0.1:8090`, `PANOVA_JOB_INTERNAL_TOKEN=<same token>`
   - `PANOVA_JOB_EXECUTOR_ENABLED=true`, `PANOVA_JOB_ADMIN_ADDRESSES=http://127.0.0.1:8090/job-admin`, `PANOVA_JOB_ACCESS_TOKEN=<same token>`
4. Verify and start `panova-job-server` alongside `panova-boot`:

```bash
# 1. Run full checks and tests (Checkstyle, Spotless, Javadoc)
./gradlew check

# 2. Start the scheduler server
./gradlew bootRun
```

5. Sign in to the admin console and open **System Management → Job Scheduling** (`系统管理 → 任务调度`) to verify that `panova-boot-executor` registers automatically and manage jobs without extra scheduler credentials.

## Communication & Security Boundaries

- `/job/management/**`: Accepts proxied management calls only from `panova-boot` `job-bridge`, enforces `X-Panova-Job-Internal-Token`, and applies row-level data scope filtering from `scope` and business inputs from `payload` matching the main database.
- `/job-admin/api/**`: Handles executor heartbeats (`registry`, `registryRemove`, `callback`) and authorized OpenAPI calls (`addJob`, `updateJob`, `removeJob`, `startJob`, `stopJob`, `triggerJob`), authenticated via `XXL-JOB-APPNAME` and `XXL-JOB-ACCESS-TOKEN`.
- Failed-job alarms call `POST {PANOVA_JOB_BRIDGE_ALARM_URL}` with `X-Panova-Job-Internal-Token`, triggering notifications in `panova-boot` via `SysMessageApi` using the `job.task.failed` template.

## Development Conventions

See [AGENTS.md](AGENTS.md) for package layering, SPDX license headers, and Checkstyle/Spotless guidelines, and [gradle/libs.versions.toml](gradle/libs.versions.toml) for centralized dependency versions.
