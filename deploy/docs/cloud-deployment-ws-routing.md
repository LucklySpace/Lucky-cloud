# 云部署：多区域 WS 节点路由

把「登录动态返回 wsEndpoint」这套已实现的路由架构落到云上。代码零改动，只是**部署时给每个
connect 节点设对环境变量 + 配对 DNS/证书**。契约与代码位置见
[connect application.yml](../../im-connect/im-connect-springboot/src/main/resources/application.yml)
（`nacos.discovery.metadata.region/publicWsEndpoint`）与
[im-auth application.yml](../../im-auth/im-auth-service/src/main/resources/application.yml)
（`auth.connect-routing.country-region-map`）。

---

## 0. 唯一需要拍板的决策：WS 走不走 Cloudflare 橙云？

Web/API 走橙云（🟧，CDN+WAF+隐藏源站）没有争议。**争议只在 WS 子域**：

| 方案 | Cloudflare 记录 | TLS 在哪终止 | 适用 |
|---|---|---|---|
| **A. 灰云直连（推荐）** | `ws-sg-01` = 🔘 DNS-only | 节点自己的 Nginx（Let's Encrypt）| 百万级长连接、成本敏感、要 SO_REUSEPORT/多端口 |
| B. 橙云代理 | `ws-sg-01` = 🟧 Proxied | Cloudflare 边缘 | 想要 CF 抗 D、可接受其限制 |

**为什么推荐 A（灰云）承载 WS**：

1. **Cloudflare 有 ~100s WebSocket 空闲超时**。本项目心跳 `heartBeatTime=30000`（30s，见
   [application-prod.yml:49](../../im-connect/im-connect-springboot/src/main/resources/application-prod.yml)），
   30s < 100s **能活**——但一旦有人把心跳调过 ~90s，橙云会静默掐连接。灰云无此坑。
2. 橙云按流量/连接计费与限流，百万持久连接不是它的设计目标；灰云让 WSS 直达源站，
   延迟少一跳、容量只受你机器限制。
3. 你已有边缘 Nginx（[lucky-edge.conf](../nginx/lucky-edge.conf)：TLS 终止 + 每 IP 限速 +
   慢连接防护 + WS 升级），灰云正好把这层用起来；抗 D 由它 + Sentinel + `PerIpConnectionLimitHandler`
   分层兜底（见 [ddos-defense.md](ddos-defense.md)）。

> 结论：**API/Web/admin 橙云，`ws-*`/`live-*` 灰云直连**。下文按方案 A 写；要用 B 只需把对应记录切橙云、
> 并确认心跳 < 90s，其余不变。

---

## 1. Cloudflare DNS 记录

假设 SG 两台 connect（公网 IP `1.1.1.1` / `1.1.1.2`）、JP 一台（`2.2.2.2`）：

| 类型 | 名称 | 内容 | 代理 | 说明 |
|---|---|---|---|---|
| A | `@` (luckyweb.net) | 官网 IP | 🟧 | 官网 |
| A | `api` | 网关 IP | 🟧 | API Gateway（登录也在这）|
| A | `admin` | 管理后台 IP | 🟧 | |
| A | **`ws-sg-01`** | `1.1.1.1` | 🔘 **DNS-only** | SG connect 01 |
| A | **`ws-sg-02`** | `1.1.1.2` | 🔘 **DNS-only** | SG connect 02 |
| A | **`ws-jp-01`** | `2.2.2.2` | 🔘 **DNS-only** | JP connect 01 |
| A | `live-sg` | LiveKit SG IP | 🔘 或 🟧 | 媒体，视 LiveKit 部署 |

新增/迁移/下线节点 = 加/改/删一条 A 记录 + 起/停一台节点。**客户端永不改**（登录动态下发）。

---

## 2. 每台 connect 节点的部署配方

一台节点 = 三件套：**环境变量**（自报身份给 Nacos）+ **Nginx**（终止 TLS、反代本机 19000）+ **证书**。

### 2.1 环境变量（决定它在 Nacos 里长什么样）

以 `ws-sg-02` 为例：

```bash
IM_CONNECT_REGION=ap-sg
IM_CONNECT_PUBLIC_WS_ENDPOINT=wss://ws-sg-02.luckyweb.net/im
IM_CONNECT_BROKER_ID=broker-sg-02          # 全局唯一，同区顺延
IM_CONNECT_WS_PATH=/im
NACOS_SERVER_ADDR=<nacos内网地址>:8848      # 所有节点注册到同一个 Nacos
# IP 无需配：节点自动上报本机 IP（或 nacos.discovery.ip 覆盖为公网 IP，见下 §4）
```

区域取值须与 im-auth 的 `country-region-map` 目标一致（`ap-sg/ap-jp/ap-kr/us/eu`…）。

### 2.2 Nginx（每节点一份，只改 server_name + upstream 指本机）

复用 [lucky-edge.conf](../nginx/lucky-edge.conf)，每台节点改两处：

```nginx
server_name  ws-sg-02.luckyweb.net;              # ← 本节点子域
upstream lucky_ws { server 127.0.0.1:19000; keepalive 64; }   # 本机 connect
# location ~ ^/(im|live)/ 那段（WS 升级 + proxy_read_timeout 120s）保持不变
```

connect 的 19000 只监听 `127.0.0.1`，安全组只放 443（+ 运维 22）。

### 2.3 证书：一张通配符证书打天下

`ws-sg-01/02/...` 都是 `*.luckyweb.net` 的子域，**用 Let's Encrypt DNS-01 签一张
`*.luckyweb.net` 通配符证书**（DNS-01 用 Cloudflare API 加 TXT 记录验证，灰云也能签），
分发到每台节点的 Nginx。新增节点无需重新签证书。

```bash
certbot certonly --dns-cloudflare --dns-cloudflare-credentials /etc/cf.ini \
  -d 'luckyweb.net' -d '*.luckyweb.net'
```

---

## 3. 全链路：一次登录怎么自动选到 ws-sg-02

```
客户端 ──POST https://api.luckyweb.net/.../login──► im-auth
   im-auth: ① ConnectRegionResolver 按客户端 IP→国家→区域 得 preferredRegion=ap-sg
            ② 从 Nacos 拉全部 connect 实例（含 region/publicWsEndpoint/连接数元数据）
            ③ ConnectEndpointDirector: 区域优先 → 容量门控(摘>90%) → HRW 稳定选点
            ④ LoginVo{ region:"ap-sg",
                       wsEndpoint:"wss://ws-sg-02.luckyweb.net/im",
                       wsFallbackEndpoints:[ws-sg-01, ...] }
客户端 ──保存 routing──► 连 wss://ws-sg-02.luckyweb.net/im（灰云直达该节点 Nginx→本机19000）
        主端点失败 → 依次试 fallback（桌面 connectRouting.ts / 移动 auth.dart 都已实现）
```

---

## 4. 云上三个必须注意的点

1. **节点上报的 IP 要是「可被 Nacos 与网关访问」的地址**。多区域下建议内网互通（VPC/专线/WireGuard），
   `nacos.discovery.ip` 显式设为内网 IP；否则跨区注册会上报错网卡。**Nacos 与节点之间是内网调用，
   与客户端走的公网 WSS 是两条路**——客户端只碰 `ws-*.luckyweb.net`，永远不碰 Nacos。
2. **Nacos 是跨区共享的控制面**：所有区域的 connect 注册到同一 Nacos 集群（或同一逻辑集群）。
   Nacos 本身建议放中心区 + 多节点高可用；跨区注册延迟只影响「新节点多久对 im-auth 可见」，
   不影响已建立的 WS。
3. **心跳 vs 边缘超时**：Nginx `proxy_read_timeout 120s` > 心跳 30s ✅；若走橙云，另受 CF ~100s 约束
   （见 §0）。三者关系记牢：**心跳间隔 < 边缘/CF 空闲超时 < 服务端 heart-beat-time 判死**。

---

## 5. 最小起步（先单区，后扩区，零客户端改动）

1. 先只部 SG 一台：DNS `ws-sg-01`=🔘→该 IP，环境变量 region=ap-sg、publicWsEndpoint=`wss://ws-sg-01…/im`。
   im-auth `default-region` 设 `ap-sg`。此时所有人都定向到它，`wsFallbackEndpoints` 为空。
2. 加第二台 `ws-sg-02`：加一条 A 记录 + 起一台带 `broker-sg-02` 的节点。HRW 自动把 ~1/2 用户
   分过去、另 ~1/2 稳定不动，客户端无感。
3. 开新区（JP）：`ws-jp-01` + `country-region-map` 里 `JP=ap-jp`。JP 用户登录自动就近，SG 用户不受影响。

**每一步都只动 DNS + 节点 + im-auth 配置，前端一行不改**——这正是这套架构的目的。
