# Lucky Cloud 配置与脚本索引

本目录按“本地基础设施、远端配置发布、应用部署、网关代理、生产检查”拆分。新增脚本前优先复用这里的入口，避免每个模块各写一套部署逻辑。

## 入口

| 入口 | 用途 |
| --- | --- |
| `deploy/deploy.sh` | 本地 Docker 基础设施入口：Redis、PostgreSQL、MinIO、NSFW、Nacos、Sentinel、RabbitMQ、Kafka、LiveKit |
| `deploy/nacos/deploy-nacos-config.sh` | 将 `deploy/nacos/config/<env>` 发布到 Nacos，支持 dry-run、占位符渲染、敏感字段脱敏预览 |
| `deploy/scripts/check-secrets.sh` | 生产发布前密钥检查，拦截缺失项和弱默认值 |
| `deploy/docker/apps/docker-compose.apps.yml` | 后端应用容器编排 |
| `deploy/nginx/nginx-lucky.sh` | 本地 Nginx 编译、启动、停止、重启、状态检查 |

## 配置归属

| 配置 | 归属 | 说明 |
| --- | --- | --- |
| `deploy/docker/.env` | 本地 Docker 基础设施 | 只用于本地/开发 compose，生产必须覆盖弱默认密码 |
| `deploy/nacos/.env.local` | 本地 Nacos 发布变量 | 对应 `deploy/nacos/config/local` |
| `deploy/nacos/.env.dev` | Dev 服务器 Nacos 发布变量 | 对应 `deploy/nacos/config/dev` |
| `deploy/nacos/.env.prod` | Prod Nacos 发布变量 | 对应 `deploy/nacos/config/prod` |
| `deploy/sql/*.sql` | PostgreSQL 初始化 | 仅数据卷首次创建时执行，按数字前缀排序 |
| `deploy/docker/livekit.yaml` | LiveKit 本地配置 | Docker compose 通过文件挂载加载 |
| `deploy/redis/redis.conf` | Redis 本地配置 | 密码必须与 `deploy/docker/.env` 一致 |

## Nacos 规范

- 命名空间由环境决定：`local`、`dev`、`prod`。
- 配置文件使用 `${VAR}` 占位符，变量从对应 `.env.<env>` 注入。
- 发布前先执行 dry-run：

```bash
deploy/nacos/deploy-nacos-config.sh --env dev --dry-run --skip-health
```

- 中间件密码只放在环境变量或运维密钥文件里，不写死到模块 `application.yml`。

## 安全检查

生产发布前执行：

```bash
deploy/scripts/check-secrets.sh /path/to/prod.secrets.env
```

检查范围包括：

- JWT、AES、RSA、签名密钥
- PostgreSQL、Redis、RabbitMQ、MinIO
- Nacos auth token/identity
- Sentinel Dashboard 密码

## POM 规范

- Java、Spring、Spring Cloud、MapStruct、Lombok 等版本统一由根 `pom.xml` 管理。
- 子模块确有独立编译器配置时，版本必须引用根属性，例如 `${lombok-mapstruct-binding.version}`。
- WebFlux 依赖只保留在确实使用 Reactor/WebClient/WebFilter 的模块；迁移到 Spring MVC 时要同步改 Controller、Filter、参数解析器和测试。
