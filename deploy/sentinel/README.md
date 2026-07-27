# Sentinel Dashboard

用于 Lucky Cloud 后端接口流控、熔断与网关路由保护的 Sentinel 控制台部署脚本。

## Docker Compose

推荐随基础设施一起启动：

```bash
deploy/deploy.sh infra
```

单独启动 Sentinel：

```bash
deploy/deploy.sh sentinel
```

Compose 使用 `deploy/docker/.env` 中的配置：

```properties
SENTINEL_BIND=127.0.0.1
SENTINEL_DASHBOARD_PORT=8858
SENTINEL_DASHBOARD_USERNAME=sentinel
SENTINEL_DASHBOARD_PASSWORD=change_me
SENTINEL_DASHBOARD_JAR=../sentinel/sentinel-dashboard-1.8.8.jar
```

`deploy/deploy.sh` 会自动下载 Dashboard jar 到 `deploy/sentinel/`。生产或公网环境不要使用示例密码，并通过防火墙限制 `8858` 访问来源。

## Standalone Script

```bash
chmod +x deploy/sentinel/sentinel-dashboard.sh
SENTINEL_DASHBOARD_PORT=8858 deploy/sentinel/sentinel-dashboard.sh start
deploy/sentinel/sentinel-dashboard.sh status
deploy/sentinel/sentinel-dashboard.sh restart
deploy/sentinel/sentinel-dashboard.sh stop
```

默认会从 Alibaba Sentinel GitHub Release 下载 `sentinel-dashboard-1.8.8.jar`，并在
`/opt/lucky-cloud/sentinel/.env` 生成控制台账号密码。该 `.env` 只保留在服务器本地，不要提交仓库。

应用侧默认配置：

```yaml
spring.cloud.sentinel.transport.dashboard: ${SENTINEL_DASHBOARD:139.180.139.212:8858}
```

安全建议：

- 控制台端口只对白名单 IP 开放。
- 服务端 `8719+` Sentinel command 端口只允许 Dashboard 所在机器访问。
- 网关使用 `gw-flow/degrade` 规则；普通服务使用 `flow/degrade` 规则。
