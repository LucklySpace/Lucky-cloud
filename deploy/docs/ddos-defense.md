# Lucky Cloud · DDoS / 洪水攻击防御手册

> 分层防御 + 落地清单 + 应急预案。本轮已实现 ①②③④(见各层「已落地」)，层 0 与 5 为部署侧动作。
> 核心认知：**单机吸收不了体积型 DDoS**——L3/L4 洪水靠上游清洗，应用层(本仓这几层)负责 L7 与资源耗尽。

---

## 威胁分层与防御对位

| 层 | 攻击 | 防御手段 | 本仓落地 |
|---|---|---|---|
| L3/L4 体积型 | SYN/UDP/放大洪水 | 上游清洗/CDN、隐藏源站、内核限速 | 层0（部署）、层5（内核） |
| L7 请求洪水 | HTTP flood、慢速(slowloris)、打热点端点 | 边缘限速+超时、网关令牌桶、Sentinel 流控/熔断 | ①②③ |
| 长连接 | WS 连接洪水、连接耗尽、单连接刷消息 | 每 IP 连接/新建限速、消息级令牌桶、握手超时 | ①④ |

---

## 层 0 · 上游清洗 + 隐藏源站（部署侧，ROI 最高）
1. 套 **CDN/高防**（Cloudflare / 阿里云 DDoS 高防 / 腾讯云大禹 / VPS 自带防护）。
2. **隐藏并更换源站 IP**（`66.42.60.74` 已暴露）；源站防火墙**只放行清洗节点回源 IP 段**，否则可直连绕过。
3. 应用端口只监听 `127.0.0.1`（见层1），安全组仅放行 `443`（+ 运维 `22`，且收敛到跳板/VPN）。
4. 若用 CDN：在 `lucky-edge.conf` 里配 `set_real_ip_from <回源段>` + `real_ip_header`，否则每 IP 限速会失真为节点 IP。

---

## 层 1 · 边缘反代 Nginx（TLS + 限速 + 防 slowloris）✅已落地
**文件**：[`deploy/nginx/lucky-edge.conf`](../nginx/lucky-edge.conf)

- 443 终止 TLS（TLSv1.2/1.3 + HSTS + 安全头）；80→443 跳转；同时解决"API 明文 HTTP"隐患。
- 路由：`/im/`、`/live/` → `127.0.0.1:19000`(wss)；其余 → `127.0.0.1:9191`(网关)。
- **每 IP 限速**：`limit_req`（API 20r/s、登录 1r/s、WS 握手 5r/s）+ `limit_conn`（HTTP 50、WS 20），超限 429。
- **防 slowloris**：`client_header/body_timeout`、`send_timeout` 收紧 + 请求体/头缓冲上限。

部署：
```bash
# 1) 应用端口改为仅本机监听（9191/19000 bind 127.0.0.1），安全组只放行 443/22
# 2) 放证书到 /etc/nginx/certs/，改 server_name 与（如用CDN）set_real_ip_from
cp deploy/nginx/lucky-edge.conf /etc/nginx/conf.d/lucky-edge.conf
nginx -t && systemctl reload nginx
```
验证：`curl -I https://<域名>/`（应 200/404 且带 HSTS 头）；连打压测应见 `429`。

> **客户端需同步改**（见文末「客户端改动」）：API→`https://<域名>`，WS→`wss://<域名>/im`。

---

## 层 2 · 网关限流 RequestRateLimiter（按 IP/用户 · Redis 令牌桶）✅已落地
**代码**：[`RateLimiterConfig.java`](../../im-gateway/src/main/java/com/xy/lucky/gateway/config/RateLimiterConfig.java) ·
**路由**：[`gateway-routes-web.yml`](../../im-gateway/src/main/resources/gateway-routes-web.yml)

- `ipKeyResolver`（按真实 IP，取值收口 `IPAddressUtil`，防伪造）、`userKeyResolver`（按 `X-User-Id`，回退 IP）。
- 已在热点路由挂 `RequestRateLimiter`（Redis 分布式令牌桶，全实例共享）：
  | 路由 | replenish(r/s) | burst |
  |---|---|---|
  | im-auth（无鉴权热点） | 5 | 10 |
  | im-oss（上传/下载） | 20 | 40 |
  | im-business | 20 | 40 |
  | im-message | 30 | 60 |
- 超限返回 `429`。依赖网关已有的响应式 Redis（无需新增依赖）。
- **与 Sentinel 分工**：本层管"谁"（单 IP/用户细粒度），Sentinel 管"整条路由"（全局 QPS + 熔断），不重复计数。
- 调优：阈值按真实峰值 QPS 的 1.5~2 倍设；WS 路由(`/im`,`/live`)不挂本过滤器（长连接由边缘 `limit_conn` + 层4治理）。

---

## 层 3 · Sentinel 流控 + 熔断降级（按路由全局 QPS + 下游保护）✅已具备
**接线**（既有）：[`application-web.yml`](../../im-gateway/src/main/resources/application-web.yml) 的
`spring.cloud.sentinel.datasource`（gw-flow / degrade 从 Nacos 动态加载）+ `SentinelBlockHandlerConfig`（统一阻断响应）。

**规则**（已有，可调）：
- [`im-gateway-gw-flow-rules.json`](../nacos/prod/im-gateway-gw-flow-rules.json)：每路由全局 QPS（auth 800 / message 5000 / oss 1000 …）。
- [`im-gateway-degrade-rules.json`](../nacos/prod/im-gateway-degrade-rules.json)：异常比例熔断（>50%/10s 窗口，断 10s），保护雪崩。

发布/更新规则（Nacos 控制台或 API，dataId 与 datasource 对应）：
```
dataId=im-gateway-gw-flow-rules   group=<nacos.config.group>   type=json   ← 内容取上面 gw-flow 文件
dataId=im-gateway-degrade-rules   group=<nacos.config.group>   type=json   ← 内容取上面 degrade 文件
```
调优建议：gw-flow 的 count 设为单节点承载力；degrade 可对 `im-oss`（大文件慢）补一条慢调用比例规则（grade=0）。

---

## 层 4 · WebSocket 限流（im-connect）✅已落地/已具备
**代码**：[`PerIpConnectionLimitHandler`](../../im-connect/im-connect-springboot/src/main/java/com/xy/lucky/connect/netty/PerIpConnectionLimitHandler.java)
（新增，pipeline 全局护栏后、握手前）；配置 [`NettyProperties`](../../im-connect/im-connect-springboot/src/main/java/com/xy/lucky/connect/config/properties/NettyProperties.java)。

本仓 WS 侧本就具备：全局连接上限、握手超时(10s)、帧大小上限、**单连接消息速率**。本轮补齐**每 IP 连接数/新建速率**。
配置键（`lucky.im.connect.netty.*`，默认 0=关，按容量开启）：
```yaml
lucky:
  im:
    connect:
      netty:
        max-connections: 500000                 # 单节点全局连接上限(既有)
        per-ip-limit-enabled: true              # 每IP连接护栏总开关(新增,默认false=关且不入pipeline)
        max-connections-per-ip: 30              # 每 IP 并发连接上限(开关开启时生效;0=该子项不限)
        max-new-connections-per-ip-per-second: 20  # 每 IP 每秒新建上限(同上)
        max-tracked-ips: 200000                 # 每IP跟踪表内存护栏(新增)
        max-upstream-messages-per-second: 50    # 单连接上行消息速率(既有,建议开启)
        handshake-timeout-seconds: 10           # 握手/鉴权读空闲超时(既有,防慢速半开)
```
**重要（代理场景）**：一旦前置 Nginx(层1)，Netty 只看到回源 IP，`PerIpConnectionLimitHandler` 对**环回地址自动放行**，
每 IP 治理以边缘 `limit_conn/limit_req`（层1）为权威。本层主要在**直连(未反代)**时兜底——当前 19000 直挂公网即属此情形，
上线 Nginx 前它是实打实的防护。

---

## 层 5 · 内核/主机 + 观测/预案（部署侧）
- 内核：`net.ipv4.tcp_syncookies=1`、缩短 `tcp_synack_retries`、放大 `somaxconn`/`netdev_max_backlog`/`nf_conntrack_max`。
- nftables/iptables：每 IP `connlimit` + 新建 `hashlimit`，丢弃 `INVALID`；SSH 收走 + fail2ban + 仅密钥。
- 观测（已有 Prometheus/actuator）：告警项 = 连接数、QPS、4xx/5xx 比例、P99 延迟、conntrack 使用率、网关 `429`/Sentinel 阻断计数。
- 应急 runbook：① 开 CDN "Under Attack"/挑战页 → ② 收紧 Sentinel gw-flow 阈值(Nacos 热更) → ③ 封源 IP 段(nftables/CDN) → ④ 水平扩容 → ⑤ 联系清洗厂商。

---

## 客户端改动（配合层1 上 TLS 后）
- **lucky-mobile** `.env`：`USE_HTTPS=true`、`API_HOST=<域名>`、`WS_PROTOCOL=wss`、WS 指向 `wss://<域名>/im`；恢复 iOS ATS(见安全审计 M4)。
- **lucky-client**：API baseURL→`https://<域名>`，WS→`wss://<域名>/im`。
- 域名 + 443 后即可被 CDN 免费版代理（自定义端口需 Spectrum/付费）。

## 参数速查
| 位置 | 键/项 | 默认(本仓) | 说明 |
|---|---|---|---|
| Nginx | `limit_req api/auth/ws` | 20/1/5 r/s | 每 IP 请求速率 |
| Nginx | `limit_conn http/ws` | 50/20 | 每 IP 并发 |
| 网关 | RequestRateLimiter auth/oss/msg | 5/20/30 r/s | 每 IP 令牌桶 |
| Sentinel | gw-flow auth/message | 800/5000 QPS | 每路由全局 |
| Sentinel | degrade | 异常比>0.5/10s | 熔断 10s |
| WS | max-connections-per-ip | 30 | 每 IP 并发长连接 |
| WS | max-upstream-messages-per-second | 50 | 单连接消息速率 |

## 上线验证清单
- [ ] `9191/19000` 已改为仅 `127.0.0.1` 监听，安全组只放 `443/22`
- [ ] `https://<域名>` 正常、带 HSTS；`http` 302→`https`
- [ ] wss 握手成功、掉线重连正常
- [ ] 压测单 IP：API 超阈值见 `429`；WS 超并发见连接被拒
- [ ] Nacos 上 gw-flow/degrade 规则已发布、Sentinel 阻断生效
- [ ] 监控告警接通（连接数/QPS/429/5xx）
