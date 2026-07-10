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
- Nacos
- RabbitMQ

PostgreSQL 首次创建数据卷时，会自动执行：

- `deploy/sql/init.sql`
- `deploy/sql/seed.sql`

## 常用命令

```bash
# 初始化 Docker 基础设施和数据库
deploy/deploy.sh

# 只启动基础设施
deploy/deploy.sh infra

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
| RabbitMQ | `http://127.0.0.1:15672` | `lucky / lucky` |
| MinIO Console | `http://127.0.0.1:9090` | `lucky / lucky_admin` |
| PostgreSQL | `127.0.0.1:5432/im-core` | `lucky / lucky` |
| Redis | `127.0.0.1:6379` | password `lucky` |

## 配置文件

- Docker 基础设施变量：`deploy/docker/.env`
- Redis 配置：`deploy/redis/redis.conf`
- 数据库初始化：`deploy/sql/init.sql`、`deploy/sql/seed.sql`
- Nacos 配置发布：`deploy/nacos/deploy-nacos-config.sh`

`deploy/nacos` 下的配置发布脚本仍保留，用于后续应用需要接入 Nacos 时手动发布配置；它不属于默认 Docker/数据库初始化的必要步骤。

本地 Docker Nacos 显式设置 `NACOS_AUTH_ENABLE=false`，仅关闭客户端 API 鉴权；Nacos 3 控制台鉴权仍按官方默认开启，首次进入控制台时请初始化管理员密码。

## 数据库初始化说明

PostgreSQL 官方镜像只会在数据目录为空时执行 `/docker-entrypoint-initdb.d`。因此：

- 首次 `deploy/deploy.sh` 会自动初始化数据库。
- 已经存在 `postgres_data` volume 时，不会重复执行 SQL。
- 需要重建干净数据库时，使用 `down -v` 清空数据卷。

`seed.sql` 使用 `ON CONFLICT DO NOTHING`，支持在手动导入时避免重复演示数据报错。

## 排障

- Nacos readiness 超时：访问 `http://127.0.0.1:8080/v3/console/health/readiness`，并查看 `docker logs lucky-cloud-nacos`。
- Nacos 客户端 403：确认使用 `local` profile，且 `deploy/docker/.env` 中 `NACOS_AUTH_ENABLE=false`；本地应用不应注入 Nacos 用户名密码。
- Redis 密码错误：确认 `deploy/docker/.env` 与 `deploy/redis/redis.conf` 中密码一致，默认都是 `lucky`。
- SQL 未执行：通常是 PostgreSQL 数据卷已存在，执行 `down -v` 后重新初始化。
- 端口冲突：检查本机是否已有服务占用 `6379`、`5432`、`9000`、`9090`、`8848`、`9848`、`15672`、`5672`。
