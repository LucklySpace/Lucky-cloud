# im-gateway 测试方案（短码 GW）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `GW-<序号>`；优先级 P0–P3；类型 F/B/N/C/S/D/X/P。
> 基础设施模块，聚焦**过滤器链契约 + 限流/灰度/鉴权关键路径**，不堆砌 UI 式用例。

## 1. 模块概览

- **职责**：全域唯一公网入口。承担路由转发（HTTP + WebSocket）、IP 频控/黑名单、接口签名验签、JWT 鉴权与令牌撤销/版本校验、防重放、灰度命中、分布式令牌桶限流、Sentinel 路由级流控/熔断、安全响应头。分 **web**（`im-gateway-web`）与 **ws**（`im-gateway-ws`）两 profile 部署。
- **关键组件**（`com.xy.lucky.gateway`）：
  - 全局过滤器（按 `getOrder()` 从小到大执行）：
    | 类 | order | 职责 |
    |---|---|---|
    | `SecurityResponseHeaderFilter` | `HIGHEST_PRECEDENCE` | 响应期加安全头（`beforeCommit`）|
    | `TrustedHeaderFilter` | -300 | **剥除入站的 `X-User-Id`/`X-Gray-Tag`**（防客户端伪造身份头）|
    | `BlackListFilter` | -200 | IP 频控 + 违规累计封禁（Redis）|
    | `ApiSignFilter` | -180 | HMAC-SHA256 签名验签 + nonce 防重放（默认关）|
    | `GatewayAuthFilter` | -150 | JWT 校验 + 黑名单 + 令牌版本 + 防重放 + 注入 `X-User-Id` |
    | `GrayGlobalFilter` | -100 | 灰度三规则命中，写 `X-Gray-Tag` |
  - 配置：`RateLimiterConfig`（`ipKeyResolver`@Primary / `userKeyResolver`）、`SentinelBlockHandlerConfig`、`NettyServerConfig`、`CachedRouteRepository`、`GatewayCorsConfiguration`。
  - 属性：`GatewayAuthProperties`（前缀 `lucky.im.gateway.security`：`auth`/`ipGuard`/`sign`）、`GrayProperties`。
  - 工具：`IPAddressUtil`（可信代理下才采信 `X-Real-IP`）、`SignUtils`（HMAC-SHA256）、`ResponseUtil`。
- **上下游依赖**：`ReactiveStringRedisTemplate`（限流/黑名单/nonce/令牌版本/签名密钥）、Nacos（路由/Sentinel 规则/服务发现）、Sentinel Dashboard、下游全部 `im-*` 服务（`lb://` / `lb:ws://`）。
- **对外契约**：
  - **错误响应体**：`ResponseUtil.writeJson` → `{code:<HTTP 状态整数>, message:<符号串>, timestamp}`。符号串如 `MISSING_TOKEN`/`INVALID_TOKEN`/`TOKEN_REVOKED`/`TOKEN_VERSION_INVALID`/`IP_BANNED`/`RATE_LIMITED`/`SIGNATURE_INVALID`/`REPLAY_ATTACK_DETECTED`/`TIMESTAMP_OUT_OF_RANGE`。
  - 共享枚举 `ResultCode` 保留网关域码（模块 07）：`GATEWAY_TOKEN_MISSING(701401)`、`GATEWAY_TOKEN_REVOKED(701404)`、`GATEWAY_IP_BANNED(702403)`、`GATEWAY_SIGNATURE_INVALID(702422)`、`GATEWAY_REPLAY_DETECTED(702423)` 等；**响应式过滤器当前直接发符号串，不经此枚举**（契约测试需锁定符号串，见 §3.7）。
  - 注入下游头：`X-User-Id`（鉴权后）、`X-Gray-Tag`（灰度命中后）。
  - Redis 键约定：`im-gateway:ip:guard:{ban|cnt|violations}:*`、`gw:auth:nonce:{uid}:{nonce}`、`gw:sign:nonce:{appId}:{nonce}`、签名密钥前缀 `auth:sign:secret:`、令牌黑名单/版本键由 `core.AuthTokenKeys` 与 im-auth 共用。

## 2. 测试策略（本模块）

- **单元**（主）：各 `GlobalFilter` 用 `MockServerWebExchange` + mock `ReactiveStringRedisTemplate` 驱动，验证放行/拦截/头注入/order。灰度命中判定、IP 解析、签名计算为纯函数，重点覆盖。
- **契约**：路由表 `gateway-routes-{web,ws}.yml`（路由数、`StripPrefix`、WS `Upgrade` 谓词、限流阈值）；错误响应符号串集合；WS profile 的 netty/httpclient 硬约束（禁 fixed 池、禁 idle-timeout）。
- **集成**：Redis（令牌桶/黑名单/nonce/版本）+ Nacos（Sentinel 规则）真实拉起，验证限流计数、封禁、Sentinel 429/503 兜底。
- **非功能**：百万 WS 连接下 netty 参数；限流并发正确性；鉴权/签名安全负向。
- **高风险区**：① WS 池类型与 idle-timeout（配错即击穿并发）；② `TrustedHeaderFilter` 漏剥身份头（越权）；③ 令牌撤销/版本键与 im-auth 漂移（登出不生效）；④ 防重放窗口/nonce 幂等；⑤ IP 取值在可信代理外采信转发头（伪造来源）。

## 3. 功能用例（按子域分表）

### 3.1 路由转发

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-001 | P0 F | web profile 加载 `gateway-routes-web.yml` | 请求 `/auth/login` | 命中 `im-auth` 路由，`StripPrefix=1` 后转 `lb://im-auth` 的 `/login` |
| GW-002 | P0 F | ws profile | 带 `Upgrade: websocket` 头请求 `/im/**` | 命中 `im-connect-ws`（`lb:ws://im-connect`）；无 `Upgrade` 头时命中 `im-connect` HTTP 路由并 `StripPrefix=1` |
| GW-003 | P1 C | 路由源在 Nacos 变更 | 触发 `CachedRouteRepository` 刷新（`route-cache` data-id） | 新路由生效、旧路由失效，无需重启 |
| GW-004 | P2 N | — | 请求未定义前缀 `/nope/**` | 无匹配路由 → 404，不误转下游 |

### 3.2 令牌桶限流（RequestRateLimiter，按 IP/用户）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-010 | P0 F | `im-auth` 路由令牌桶 replenish=5/burst=10，`#{@ipKeyResolver}` | 同 IP 1s 内发 >10 次 | 超出部分 429，键为 `ip:<真实IP>` |
| GW-011 | P0 B | 同上 | 稳态维持 5 r/s | 持续放行不 429（补充速率=消耗速率）|
| GW-012 | P1 F | `userKeyResolver` 路由，带 `X-User-Id` | 同用户跨 IP 请求 | 按 `u:<userId>` 计数（跨实例经 Redis 共享）|
| GW-013 | P1 D | `userKeyResolver` 路由，**无** `X-User-Id` | 匿名请求 | 回退按 `ip:<IP>` 计数，避免所有匿名落同一桶互相误伤 |
| GW-014 | P1 F | 多路由不同阈值 | 对 `im-message`(30/60)/`im-oss`(20/40)/`im-business`(20/40) 分别压 | 各路由独立按 yml 阈值限流，互不串桶 |
| GW-015 | P2 S | `RateLimiterConfig` 两个 `KeyResolver` | 启动 | `ipKeyResolver` 标 `@Primary`，默认工厂按类型注入不歧义；yml `#{@ipKeyResolver}`/`#{@userKeyResolver}` 按名取 bean 成功 |

### 3.3 Sentinel 路由级 QPS / 熔断

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-020 | P0 F | Nacos 下发 `gw-flow` 规则（某路由 QPS 上限） | 压该路由超阈值 | `SentinelBlockHandlerConfig` 兜底 → **429** `{message:"请求过于频繁，请稍后重试"}` |
| GW-021 | P0 F | Nacos 下发 `degrade` 规则触发熔断 | 触发 `DegradeException` | 兜底 → **503** `{message:"服务暂时不可用，请稍后重试"}` |
| GW-022 | P1 X | 令牌桶(按谁) + Sentinel(按整条路由) 同时开 | 同路由施压 | 两层互补不重复计数：一个针对来源、一个针对路由；先触发者先拦 |
| GW-023 | P2 F | `spring.cloud.sentinel.eager=true` | 启动 | Sentinel 立即初始化并连 dashboard，规则数据源从 Nacos 加载 |

### 3.4 灰度 GrayGlobalFilter（三规则）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-030 | P0 F | `gray.enabled=true` | 带 `X-Gray: true` 显式头 | 命中，`X-Gray-Tag = version`；写入 exchange 属性 `grayTag` |
| GW-031 | P1 F | 同上 | `X-Gray: canary-2`（自定义泳道） | 命中，`X-Gray-Tag = canary-2`（按头值指定泳道）|
| GW-032 | P1 N | 同上 | `X-Gray: false`/`0`/`no`/`off` | 视为不命中 → 走稳定版，不写标签 |
| GW-033 | P0 F | uid 白名单含 `U1` | 鉴权后 `userId=U1`（无显式头） | 命中灰度 |
| GW-034 | P0 B | percentage=30 | 多 uid 请求 | `Math.floorMod(uid.hashCode(),100) < 30` 者命中；同一 uid 结果稳定（幂等哈希）|
| GW-035 | P0 N | percentage=100 | **匿名**请求（无 uid） | 不命中：匿名仅认显式头，不参与白名单/比例 |
| GW-036 | P1 F | WS 握手 `/im?uid=U1`（鉴权下沉 netty，无 `X-User-Id` 头） | uid 走查询参数 | 白名单/比例灰度对 WS 同样生效 |
| GW-037 | P2 S | order=-100 | 与 `GatewayAuthFilter`(-150) 协作 | Gray 在 Auth **之后**（读到其写入的 `userId`）、在 LB 之前（选实例时标签就绪）|

### 3.5 鉴权 / 令牌撤销 / 版本 / 防重放（GatewayAuthFilter）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-040 | P0 F | auth 开启 | 合法 `Authorization: Bearer <token>` | 校验通过，注入 `X-User-Id`，转下游 |
| GW-041 | P0 N | — | 缺 token | 401 `MISSING_TOKEN` |
| GW-042 | P0 N | — | 非法/过期 token | 401 `INVALID_TOKEN`；`getUsername` 为空 → `INVALID_TOKEN_USER` |
| GW-043 | P0 S | `checkBlacklistEnabled=true`，token 已登出写入黑名单键 | 携该 token 请求 | 401 `TOKEN_REVOKED`；键经 `AuthTokenKeys.blacklistKey`（与 im-auth 共用，防前缀漂移）|
| GW-044 | P0 S | `checkTokenVersionEnabled=true`，Redis 版本键 > token 内 ver（改密码/强制登出后）| 携旧 token 请求 | 401 `TOKEN_VERSION_INVALID`（即时失效，不等自然过期）|
| GW-045 | P1 B | 版本键缺失/非数字 | 携任意 token | 按版本 0 处理放行（老部署平滑兼容）|
| GW-046 | P0 S | `replayProtectionEnabled=true`，写操作 | POST 缺 `X-Nonce`/`X-Timestamp` | 400 `MISSING_NONCE_TIMESTAMP` |
| GW-047 | P0 B | 同上，`timestampWindowSeconds=300` | 时间戳偏差 > 300s | 400 `TIMESTAMP_OUT_OF_RANGE`（支持秒/毫秒自适应）|
| GW-048 | P0 S | 同上 | 同 `(uid,nonce)` 重复提交 | 首次放行（`SETNX gw:auth:nonce:` TTL=nonceTtlSeconds），二次 400 `REPLAY_ATTACK_DETECTED` |
| GW-049 | P1 B | GET/HEAD/OPTIONS | 防重放开启 | 幂等方法跳过 nonce 校验 |
| GW-050 | P1 S | — | token 置于 URL query（`?token=`） | 网关**不**从 query 读 token（防访问日志/历史泄露）→ 视为缺 token |
| GW-051 | P1 F | `delegatedPaths` 含 `/system/**` | 请求后台路径 | 网关只透传 `Authorization`，不按 IM 规则解析（独立认证域）|
| GW-052 | P2 D | `swaggerTryoutBypassEnabled=true` + Referer 为 doc.html | Try-it-out 请求 | 放行并注入固定调试 uid；生产须关闭（默认 false）|
| GW-053 | P1 D | — | Redis 校验抛异常 | `onErrorResume` → 500 `AUTH_SYSTEM_ERROR`（不静默放行）|

### 3.6 接口签名 ApiSignFilter（默认关，`sign.enabled=false`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-060 | P1 F | 开启签名，Redis 存 `auth:sign:secret:<appId>` | 带正确 `appId/sign/nonce/timestamp` | 通过，`SignUtils.calculateSign`（字典序拼接+HMAC-SHA256）比对一致（`MessageDigest.isEqual` 常量时间）|
| GW-061 | P0 N | 同上 | 错误 `sign` | 400 `SIGNATURE_INVALID` |
| GW-062 | P0 B | `expireTimeSeconds=300` | 时间戳超时 | 400 `SIGNATURE_INVALID` |
| GW-063 | P0 S | 同 `(appId,nonce)` | 重复提交 | `SETNX gw:sign:nonce:` 失败 → 400（nonce 重放）|
| GW-064 | P1 N | JSON body 含 Map/数组/嵌套对象 | 提交 | 拒绝（`containsComplexValue`）→ 400，不静默绕过完整性校验 |
| GW-065 | P1 B | `maxBodyBytes=1MB` | body > 1MB | 413 `SIGNED_BODY_TOO_LARGE`（Content-Length 预判 + `DataBufferLimitException` 双兜底）|
| GW-066 | P2 F | 缺 secret（appId 未注册） | 提交 | 校验失败（空 secret 直接判假）|

### 3.7 IP 频控 / 黑名单（BlackListFilter）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-070 | P0 F | `ipGuard` 默认 window=5s/max=100 | 单 IP 5s 内 >100 次 | 429 `RATE_LIMITED` + `Retry-After` 头 |
| GW-071 | P0 B | `banAfterViolations=5`/`violationWindowSeconds=300` | 累计 5 个独立限流窗口 | 封禁 → 403 `IP_BANNED`，写 `ban:` 键 TTL=`banSeconds`(600) |
| GW-072 | P1 B | 单窗口内超限任意多次 | 突发 | 同一窗口只记 **1** 次违规（`current == max+1` 才累计），防启动同步突发直接触发全局封禁 |
| GW-073 | P0 S | `trustedProxies=["127.0.0.1","::1"]` | 客户端直连伪造 `X-Real-IP` | 直连非可信代理 → 不采信转发头，按真实对端 IP 计数（`IPAddressUtil`）|
| GW-074 | P1 D | Redis 异常 | 频控读失败 | `onErrorResume` 放行（降级不阻断正常流量）|
| GW-075 | P2 F | `ignore`/swagger 路径 | 请求文档路径 | 跳过频控 |
| GW-076 | P1 S | 已封禁 IP | 携任意请求 | 命中 `ban:` 键直接 403，不再计数 |

### 3.8 头安全 / 响应安全 / CORS

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| GW-080 | P0 S | `TrustedHeaderFilter`(order -300，公开路径也跑) | 客户端伪造 `X-User-Id`/`X-Gray-Tag` | 入站被剥除；下游只信网关注入值 |
| GW-081 | P1 S | `SecurityResponseHeaderFilter` | 任意响应 | 含 `X-Content-Type-Options:nosniff`、`X-Frame-Options:DENY`、`Referrer-Policy:no-referrer`、`Permissions-Policy`；移除 `Server`；TLS 时加 HSTS |
| GW-082 | P2 S | `GatewayCorsProperties` | 跨域预检 | 按白名单放行，非白名单 Origin 拒绝（见 `GatewayCorsPropertiesTest`）|

## 4. 非功能（按模块裁剪）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| GW-090 | P0 S | **WS 网关连接池** | `application-ws.yml` `httpclient.pool.type=elastic`（**严禁 fixed**：定长上限把并发 WS 卡死在池容量→击穿百万连接）|
| GW-091 | P0 S | **WS 网关空闲超时** | netty **只设** `connection-timeout=30s`（回收半开/抗 slowloris）、**刻意不设 idle-timeout**（WS 长连接大部分时间空闲，设了误杀活跃连接）|
| GW-092 | P1 B | WS 帧上限 | `websocket.max-frame-payload-length=65536`（64KB）→ 超大帧不打爆直接内存 |
| GW-093 | P1 P | 百万长连接 socket 调优 | `NettyServerConfig`：`SO_BACKLOG=65535`（实际 = min(值, OS somaxconn)）、`SO_REUSEADDR`、`TCP_NODELAY`、`SO_KEEPALIVE` |
| GW-094 | P1 C | 限流并发正确性 | 高并发下令牌桶/IP 计数经 Redis 原子操作无超发；封禁阈值不被并发突发瞬间穿透（见 GW-072）|
| GW-095 | P2 D | Nacos 短暂不可用 | 路由用 `CachedRouteRepository` 兜底；服务不因注册中心抖动退出（`fail-fast=false`）|

### DDoS 分层边界（引用 `deploy/docs/ddos-defense.md`）

5 层各司其职，本模块承担第 2、3 层，**不重复测边缘/连接层**：

| 层 | 位置 | 本文档覆盖 |
|---|---|---|
| 边缘 Nginx | TLS + 每 IP 限速 + 防 slowloris | 否（部署层）|
| **网关 RequestRateLimiter** | 令牌桶按 IP/用户 | §3.2 |
| **网关 BlackListFilter + Sentinel** | IP 违规封禁 + 路由级 QPS/熔断 | §3.3/§3.7 |
| WS 连接层 `PerIpConnectionLimitHandler` | **在 im-connect**（非本模块）| 否，见 [im-connect.md](im-connect.md)。网关的 IP 层是 BlackListFilter；WS 每 IP 连接数上限在下游 connect 强制 |
| WS 消息速率 | im-connect/im-message | 否 |

> **边界澄清**：任务提及的 “PerIpConnectionLimit” 属于 **im-connect** 的 Netty `PerIpConnectionLimitHandler`（`NettyProperties` 配置），网关侧对等能力为 `BlackListFilter` 的 IP 频控/封禁。

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-gateway/src/test`）：

| 测试类 | 覆盖 |
|---|---|
| `GatewayAuthFilterTest` | 令牌版本高低/缺键放行/版本校验开关/swagger 放行/delegated 路径/无 Referer 拒绝（8 用例）→ 对应 GW-044~052 |
| `GrayGlobalFilterTest` | 三规则：显式头 true/false/自定义泳道、白名单、比例 0/100、匿名不灰度、header/query uid、WS 握手（13 用例）→ 对应 GW-030~037 |
| `BlackListFilterTest` | IP 频控/封禁/违规累计 → GW-070~076 |
| `TrustedHeaderFilterTest` | 身份头剥除 → GW-080 |
| `GrayServiceInstanceListSupplierTest` | 灰度实例筛选（下游 LB）|
| `IPAddressUtilTest` | 可信代理 IP 解析 → GW-073 |
| `SignUtilsTest` | HMAC 签名计算 → GW-060 |
| `CachedRouteRepositoryTest` | 路由缓存刷新 → GW-003 |
| `GatewayCorsPropertiesTest` | CORS 白名单 → GW-082 |

**缺口与补测建议**：
- **P0**：`ApiSignFilter` 无端到端过滤器测（当前仅 `SignUtilsTest` 覆盖纯函数）→ 补 GW-061~065（错误签名/超时/nonce 重放/复杂 JSON 拒绝/413）。
- **P0**：`SentinelBlockHandlerConfig` 无测 → 补 GW-020/021（429 vs 503 兜底体断言）。
- **P0 契约**：WS profile 硬约束无自动化守护 → 补一条 yaml 契约测试断言 `httpclient.pool.type=elastic` 且**不含** `idle-timeout`（GW-090/091 回归项，配错即生产事故）。
- **P1**：`RateLimiterConfig` 的 `#{@ipKeyResolver}`/`#{@userKeyResolver}` 无装配测 → 补 GW-013/015（匿名回退 + `@Primary` 注入不歧义）。
- **P1 契约**：错误响应符号串集合无锁定测 → 补一条断言（GatewayAuthFilter/BlackListFilter 的 message 常量），防误改破坏客户端退避逻辑。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 路由转发（HTTP/WS/StripPrefix）| GW-001~004 | `CachedRouteRepositoryTest`（部分）|
| 令牌桶按 IP/用户 | GW-010~015 | 缺（补）|
| Sentinel 路由级 QPS/熔断 | GW-020~023 | 缺（补）|
| 灰度三规则 | GW-030~037 | `GrayGlobalFilterTest` |
| 鉴权/撤销/版本/防重放 | GW-040~053 | `GatewayAuthFilterTest`（部分）|
| 接口签名/防重放 | GW-060~066 | `SignUtilsTest`（仅纯函数）|
| IP 频控/封禁 | GW-070~076 | `BlackListFilterTest` |
| 头安全/响应安全/CORS | GW-080~082 | `TrustedHeaderFilterTest`/`GatewayCorsPropertiesTest` |
| WS 池/idle-timeout/netty（NFR）| GW-090~095 | 缺（补契约测试）|
