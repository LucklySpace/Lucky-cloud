# Lucky Cloud Docker 与数据库初始化

本目录只负责本地基础设施和 PostgreSQL 初始化。应用服务不在默认部署链路中启动。

## 一键初始化

在 `lucky-cloud` 根目录执行：

```bash
deploy/deploy.sh
```

脚本会启动：

- Redis
- PostgreSQL
- MinIO
- NSFW 审核服务
- Nacos
- Sentinel Dashboard
- RabbitMQ
- Kafka
- LiveKit

PostgreSQL 首次创建数据卷时，会自动执行：

按**文件名字母序**执行（数字前缀即执行序）。文件名统一为 `编号-库-域.sql`：`core` = 业务库 `im-core`（docker 的 `POSTGRES_DB`，initdb 默认连接），`system` = 管理库 `im-system`（文件内 `\connect` 切库，`\c` 只在该文件的 psql 会话内生效）。

**业务库 `im-core`**（IM 运行时 `im_*` 表）：

| 序 | 文件 | 内容 |
| --- | --- | --- |
| 00 | `00-common-functions.sql` | 公共函数（update_time 自动维护），必须先于建表/触发器；im-system 侧由 `30-system-rbac.sql` 切库后自建同名函数 |
| 10–24 | `1x` / `2x-core-*.sql` | 运行时业务域：user / friend / group / session / message / notice / sticker / file / call / config / push / translation / sms-log / email-log（短信/邮件发送记录，im-push 通知中心落库） |
| 31–39 | `3x-core-admin-*.sql` | 后台管理的**业务侧数据表**（仍在 im-core）：dict（枚举字典）/ sensitive-word / risk（风控）/ app-release（应用发布）/ content-review（内容审核）/ i18n（国际化）/ meta（leaf 号段 + schema 版本） |
| 50 | `50-core-foreign-keys.sql` | 外键约束（所有表建完后统一施加，消除跨域文件的建表顺序依赖） |

**管理库 `im-system`**（后台 `sys_*` / 调度 `qrtz_*` 表；表前缀即库归属）：

| 序 | 文件 | 内容 |
| --- | --- | --- |
| 30 | `30-system-rbac.sql` | 后台 RBAC（管理员/角色/菜单/组织/岗位/字典/审计）—— 含 `CREATE DATABASE "im-system"` + `\connect` 切库，**管理库由此文件创建** |
| 40 | `40-system-scheduler.sql` | im-quartz 分布式任务中心（Quartz 集群表 `qrtz_*` + 任务定义/日志） |

**种子数据 `9x-seed-<库>-*.sql`**（幂等，可重复执行）：

| 序 | 文件 | 库 | 内容 |
| --- | --- | --- | --- |
| 90 | `90-seed-core-admin-dict.sql` | im-core | 枚举字典 + 敏感词类型（各业务码值的权威出处，**必需**） |
| 91 | `91-seed-core-demo.sql` | im-core | 演示账号/好友/会话（dev 演示数据，生产可跳过） |
| 92 | `92-seed-system-admin-menus.sql` | im-system | 后台引导管理员（admin / admin123456，登录后改密）+ 角色 + 完整菜单（**必需**） |
| 93 | `93-seed-core-push-template.sql` | im-core | 离线推送默认文案模板（参考数据） |
| 94–96, 98–99 | `9x-seed-system-menu-*.sql` | im-system | 增量后台菜单：im-config（94）/ quartz（95）/ logging（96）/ sms 短信管理（98）/ email 邮件管理（99） |
| 97 | `97-seed-core-release-apps.sql` | im-core | Release API 标准客户端标识（desktop / mobile） |

> **双库**：im-system 服务用两个数据源 —— 业务数据在 `im-core`，后台 RBAC 在 `im-system`。可选独立库不在本目录：im-ai 见 `im-ai/src/main/resources/sql/ddl.sql`（pgvector），im-lbs 见 `im-lbs/im-lbs-service/src/main/resources/sql/im_lbs_schema.sql`（默认落 im-core）；ClickHouse 日志表见 `clickhouse/im_logs.sql`（仅 `lucky.im.logging.store=clickhouse` 时使用）。

> `manual/`、`migration/` 为子目录，PostgreSQL **不自动执行**：`migration/` 是**存量库**的无损增量脚本（内容均已折进上述基表，新库无需执行），`manual/` 是运维工具脚本（如 `clear-session-message.sql` 一键清消息链路数据），均用 `psql -f` 单独调用。
> 列注释统一格式：`业务含义[：码值][（单位…）]`；默认值/必填见 DDL 的 `DEFAULT` / `NOT NULL`。码值以 `31-core-admin-dict.sql` 的枚举字典为权威出处。

## 基础设施集群形态（deploy/cluster）

单机 compose 之外，`deploy/cluster/` 提供各组件的集群部署（与单机**二选一**，端口默认错开可共存演练）：
PostgreSQL 主从流复制、Redis 哨兵（可选 HAProxy 单端点，应用零改动）、Kafka 3 节点 KRaft（RF=3）、
RabbitMQ 3 节点集群。每套自带 `.env.example` 与 `smoke.sh` 冒烟脚本；应用侧接线（`DB_HOST` /
`REDIS_HOST` / `KAFKA_BOOTSTRAP_SERVERS` / `RABBITMQ_HOST`）与语义边界见 [cluster/README.md](cluster/README.md)。

## 常用命令

```bash
# 初始化 Docker 基础设施和数据库
deploy/deploy.sh

# 只启动基础设施
deploy/deploy.sh infra

# 只启动 Kafka 并初始化 IM topic
deploy/deploy.sh kafka

# 只启动 Sentinel Dashboard
deploy/deploy.sh sentinel

# 初始化基础设施后顺手发布 Nacos local 配置
deploy/deploy.sh up --with-config

# 只发布 Nacos 配置
deploy/deploy.sh config --env local

# 查看容器状态
deploy/deploy.sh status

# 查看日志
deploy/deploy.sh logs

# 停止并删除容器，保留数据卷
deploy/deploy.sh down
```

如需清空 PostgreSQL、Redis、MinIO 等持久化数据，确认数据可丢弃后执行：

```bash
docker compose -p lucky-cloud --env-file deploy/docker/.env \
  -f deploy/docker/docker-compose.yml \
  down -v
```

## 默认端口

| 组件 | 地址 | 默认账号 |
| --- | --- | --- |
| Nacos Console | `http://127.0.0.1:8080/index.html` | 首次按控制台提示初始化管理员密码 |
| Nacos API | `127.0.0.1:8848` | 本地客户端鉴权默认关闭 |
| Sentinel Dashboard | `http://127.0.0.1:8858` | `deploy/docker/.env` 中的 `SENTINEL_DASHBOARD_USERNAME / SENTINEL_DASHBOARD_PASSWORD` |
| RabbitMQ | `http://127.0.0.1:15672` | `lucky / lucky` |
| Kafka | 宿主机 `127.0.0.1:9092`，Compose 内 `kafka:29092` | 无鉴权，本地开发 |
| NSFW | `http://127.0.0.1:3333` | 无鉴权，仅本地开发 |
| LiveKit | `ws://127.0.0.1:7880` | `deploy/docker/livekit.yaml` |
| MinIO Console | `http://127.0.0.1:9090` | `lucky / lucky_admin` |
| PostgreSQL | `127.0.0.1:5432/im-core` | `lucky / lucky` |
| Redis | `127.0.0.1:6379` | password `lucky` |

## Kafka 本地部署

`deploy/deploy.sh kafka` 会启动 Kafka，并通过 `kafka-init` 预创建 IM 固定 topic。`deploy/deploy.sh infra` 也会执行相同初始化。

| Topic | 用途 |
| --- | --- |
| `im.message.upstream` | connect → message 的上行消息 |
| `im.live.upstream` | connect → live 的通话信令 |
| `im.message.mute.release` | 禁言到期释放事件 |
| `im.push.offline` | 离线推送事件 |

connect 下行 topic 包含运行期 `brokerId`，例如 `im.connect.downlink.<brokerId>`，本地 Docker Kafka 已开启自动建 topic，避免开发环境 broker 动态变化导致发送失败。

常用检查命令：

```bash
# 查看 Kafka 容器状态
docker compose -p lucky-cloud --env-file deploy/docker/.env \
  -f deploy/docker/docker-compose.yml ps kafka

# 查看 topic
docker exec lucky-cloud-kafka \
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:29092 --list

# 如果移动端或局域网服务直接访问本机 Kafka，把 deploy/docker/.env 的 KAFKA_HOST 改成本机 LAN IP 后重启 Kafka
docker compose -p lucky-cloud --env-file deploy/docker/.env \
  -f deploy/docker/docker-compose.yml up -d --force-recreate kafka
```

## 配置文件

- 配置与脚本总览：`deploy/CONFIGURATION.md`
- Docker 基础设施变量：`deploy/docker/.env`
- Redis 配置：`deploy/redis/redis.conf`
- Sentinel Dashboard：`deploy/sentinel/sentinel-dashboard-*.jar`，由 `deploy/deploy.sh` 自动下载
- 数据库初始化：`deploy/sql/*.sql`（按数字前缀序：00 函数 → 1x 业务 → 3x 管理 → 50 外键 → 9x 种子）
- Nacos 配置发布：`deploy/nacos/deploy-nacos-config.sh`

`deploy/nacos` 下的配置发布脚本仍保留，用于后续应用需要接入 Nacos 时手动发布配置；它不属于默认 Docker/数据库初始化的必要步骤。

本地 Docker Nacos 显式设置 `NACOS_AUTH_ENABLE=false`，仅关闭客户端 API 鉴权；Nacos 3 控制台鉴权仍按官方默认开启，首次进入控制台时请初始化管理员密码。

## 数据库初始化说明

PostgreSQL 官方镜像只会在数据目录为空时执行 `/docker-entrypoint-initdb.d`。因此：

- 首次 `deploy/deploy.sh` 会自动初始化数据库。
- 已经存在 `postgres_data` volume 时，不会重复执行 SQL。
- 需要重建干净数据库时，使用 `down -v` 清空数据卷。

`9x-seed-*.sql` 各自包在 `BEGIN/COMMIT` 中，且先清理本脚本管理的固定 demo 数据再插入，可重复导入。

## 排障

- Nacos readiness 超时：访问 `http://127.0.0.1:8080/v3/console/health/readiness`，并查看 `docker logs lucky-cloud-nacos`。
- Nacos 客户端 403：确认使用 `local` profile，且 `deploy/docker/.env` 中 `NACOS_AUTH_ENABLE=false`；本地应用不应注入 Nacos 用户名密码。
- Sentinel 启动失败：确认 `deploy/sentinel/sentinel-dashboard-*.jar` 已下载；执行 `deploy/deploy.sh sentinel` 会自动补齐。
- Redis 密码错误：确认 `deploy/docker/.env` 与 `deploy/redis/redis.conf` 中密码一致，默认都是 `lucky`。
- SQL 未执行：通常是 PostgreSQL 数据卷已存在，执行 `down -v` 后重新初始化。
- Kafka 启动失败：查看 `docker logs lucky-cloud-kafka`；如果改过 `KAFKA_CLUSTER_ID` 且已有 `kafka_data` volume，需要清空 volume 后重建。
- Kafka topic 缺失：执行 `deploy/deploy.sh infra`，或单独运行 `docker compose -p lucky-cloud --env-file deploy/docker/.env -f deploy/docker/docker-compose.yml up kafka-init`。
- 端口冲突：检查本机是否已有服务占用 `6379`、`5432`、`9000`、`9090`、`8848`、`9848`、`8858`、`15672`、`5672`、`9092`、`3333`、`7880`、`7881`、`3478/udp`、`50000/udp`。
