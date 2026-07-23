# Lucky Cloud 监控栈（Prometheus + Alertmanager + Grafana）

把本轮加的可观测性**能力**落地为可运行的监控栈。

## 快速起

```bash
docker compose -f deploy/monitoring/docker-compose.monitoring.yml up -d
```
- Grafana `http://<host>:3000`（admin / `GRAFANA_ADMIN_PASSWORD`，默认 `lucky_admin`，务必改）
- Prometheus `http://<host>:9090` · Alertmanager `http://<host>:9093`

## 必做三步

1. **填抓取目标**（端口由 Nacos 决定，按你的部署填）
   - `prometheus/targets/im-web-services.json` —— 各 Web 服务 `host:port`（走 `/actuator/prometheus`，本轮已全服务开启）。
   - `prometheus/targets/im-netty-services.json` —— im-connect/im-live 的 `/metrics`（**需先给这两服务加指标端点**，见下）。
   - 应用与监控栈不在同一 docker 网络时，用可达 IP:端口，或把本栈接进应用网络（compose 末尾注释）。
2. **配告警外呼**：`alertmanager/alertmanager.yml` 的 `url` 换成真实 webhook；钉钉/飞书需中间加 `prometheus-webhook-dingtalk` 之类 bridge。可与 im-message 的 `MessageAlertDispatcher`（应用级健康外呼，配 `LUCKY_IM_MESSAGE_ALERT_NOTIFY_WEBHOOK_URL`）共用同一机器人。
3. **导入面板**：Grafana → Import，ID `4701`(JVM Micrometer) + `11378`(Spring Boot HTTP)。

## 连接/通话层指标（im-connect / im-live）—— 已落地 ✅

这两个是 **Netty 服务、无 actuator**，已自建 `PrometheusMeterRegistry` 并由内嵌 HTTP `GET /metrics`（鉴权前短路）暴露 Prometheus 文本：
- **im-connect**（`ConnectMetricsConfig` + `ConnectHealthHandler` 加 `/metrics`）：JVM/系统 + `im_connect_connections_node/raw`、`im_connect_connections_rejected_total`、`im_connect_heartbeat_tracked`、`im_connect_heartbeat_refresh_queue`。
- **im-live**（`LiveMetricsConfig` + `LiveAuthHandler` 加 `/metrics`）：JVM/系统 + `im_live_call_sessions_active`、`im_live_call_rooms_active`。
- 把 `targets/im-netty-services.json` 的端口填成各自内嵌 HTTP 端口即可被抓取。

> ⚠️ `/metrics` 与 `/health` 同在客户端可达的 WS 端口上、**未鉴权**——生产应用防火墙/安全组限制为内网/监控网段可访问。
> 告警规则见 `prometheus/rules/im-alerts.yml`（实例宕/堆/CPU/5xx 已就绪；消息链路专项待确认指标名后启用）。
