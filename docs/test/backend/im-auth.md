# im-auth 测试方案（短码 AUTH）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `AUTH-<3位序号>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> 风控接入（`AuthRiskGuard`）用例只在场景层引用 [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md)，本册不重复其闸门矩阵。

## 1. 模块概览

- **职责**：统一身份认证入口——多方式登录（表单/短信/扫码）、令牌签发/刷新/吊销、短信验证码受理与投递、登录安全（异地/新设备二次验证 + ITDR 异常检测）、长连接端点定向下发、OAuth2 授权。
- **关键组件**（真实类名）：
  - 控制器：`AuthController`（`/api/{version}/auth/**`）、`OAuth2Controller`。
  - 登录编排：`AuthServiceImpl.login`（分段 `prepare→rateLimit→authenticate→risk→security→anomaly→issueTokens→endpoints`，`StopWatch` + Micrometer `auth.login`）。
  - 认证 Provider：`UsernamePasswordAuthenticationProvider`（form）、`MobileAuthenticationProvider`（sms）、`QrScanAuthenticationProvider`（scan），经 `AuthenticationManager` 按 `authType` 分发（`IMConstant.AUTH_TYPE_FORM/SMS/QR`）。
  - 令牌：`AuthTokenServiceImpl`（JWT access 默认 30min / refresh 默认 720h，`JwtUtil` 签发；`TokenVersionServiceImpl` 令牌版本；黑名单键经 `AuthTokenKeys.blacklistKey` = token SHA-256；meta 槽 `im:auth:token:meta:{userId}:{deviceId}`）。
  - 短信：`SmsServiceImpl`（HMAC-SHA256 存码 + Lua 原子消费 + 受理语义）、`SmsDeliveryGateway`（Dubbo 委托 im-push 通知中心 `NotificationRpcService`，模板 `verify.code`；渠道路由/故障转移/熔断/outbox/死信/发送记录均在 im-push `push/notify/channel/sms/`）。
  - 限流：`RateLimitServiceImpl`（`enforceDualKeyFixedWindow` 登录双维；`allowSmsSend` 短信五维单 Lua）。
  - 登录安全：`LoginSecurityServiceImpl`（设备/区域画像 + 短信挑战票据，fail-open）、`LoginAnomalyDetector`（ITDR：新设备/新省/不可能行程/密码喷洒 → LOW/MEDIUM/HIGH）、`LoginAuditRecorder`。
  - 滑块：`SliderCaptchaServiceImpl`（短信前置一次性 challenge + 轨迹签名）。
  - 端点定向：`ConnectEndpointDirector`（HRW/会合哈希，区域优先 + 90% 饱和门控 + 灰度泳道 + 最多 3 端点）、`ConnectRegionResolver`、`ConnectLoadSnapshotService`。
  - 风控闸门：`AuthRiskGuard`（`checkLogin`/`checkSms`/`requiresChallenge`/`assertLoginAllowed`，`@DubboReference(check=false,timeout=30,retries=0)` + 5s 熔断 + `DEGRADED=RECORD` 兜底）。
- **上下游依赖**：Redis（限流/验证码/画像/黑名单/端点缓存/二维码）、Dubbo（`ImAuthTokenDubboService` 令牌落库、`ImBizIdDubboService` 雪花 ID、`RiskRpcService` 风控）、Nacos `DiscoveryClient`（im-connect 实例发现）、短信供应商 HTTP。
- **对外契约**：
  - HTTP（`AuthController`，前缀 `/api/{version}/auth`）：`POST /login`、`POST /login/verify/sms`、`POST /login/verify`、`GET /qrcode`、`POST /qrcode/scan`、`GET /qrcode/status`、`GET /info`、`GET /sms`、`GET /slider/challenge`、`GET /publickey`、`GET /refresh/token`、`GET /online`、`GET /logout`、`PUT /password`、`POST /password`（调试）。
  - 返回码（真实 `ResultCode`）：`AUTH_RATE_LIMITED(201431)`、`AUTH_INVALID_CREDENTIALS(201401)`、`AUTH_AUTHENTICATION_FAILED(201402)`、`AUTH_ACCOUNT_DISABLED(201403)`、`AUTH_ACCOUNT_NOT_FOUND(201404)`、`AUTH_UNSUPPORTED_TYPE(201405)`、`AUTH_NOT_ACCOUNT_OWNER(201406)`、`AUTH_TOKEN_IS_NULL(201410)`、`AUTH_TOKEN_IS_INVALID(201411)`、`AUTH_TOKEN_EXPIRED(201412)`、`AUTH_TOKEN_VERSION_INVALID(201415)`、`AUTH_DEVICE_MISMATCH(201419)`、`AUTH_QRCODE_DUPLICATE(201421)`、`AUTH_CAPTCHA_ERROR(201426)`、`AUTH_SECOND_VERIFY_REQUIRED(201427)`、`AUTH_VERIFY_TICKET_INVALID(201428)`、`AUTH_CAPTCHA_LOCKED(201430)`、`AUTH_TOKEN_SIGN_FAILED(201501)`、`AUTH_SMS_ERROR(201500)`、`AUTH_OPERATION_FAILED(201503)`、`AUTH_VALIDATION_INCOMPLETE(201400)`；OAuth2 系 `202xxx`。
  - `LoginVo` 关键字段：`needVerify`/`verifyTicket`/`verifyReason`/`maskedMobile`（挑战流）、`accessToken`/`refreshToken`、`wsEndpoint`/`wsFallbackEndpoints`/`region`、`clientConfig`（scope∈{CLIENT,BOTH} 快照下发）。

## 2. 测试策略（本模块）

- **单元**（主力）：号码归一/签名/限流分支/令牌刷新与撤销/画像判定/HRW 定向/熔断状态机——纯逻辑，可 Mockito 打桩 Redis/Dubbo。高风险区。
- **契约**：`ResultCode` 码值、`LoginVo` 字段、SMS 渠道 SPI 签名向量（`SmsSignatureTest` 锁定）。
- **集成**：Lua 脚本（`SMS_ALLOW_SCRIPT`/`VERIFY_AND_CONSUME_SCRIPT`/`DUAL_KEY_WINDOW_INCR_SCRIPT`）须对真实 Redis 验证原子性与 TTL；令牌黑名单与网关读取口径一致性。
- **E2E**：login → 二次验证 → 端点下发 → refresh → logout 全链路。
- **非功能**：登录热路径并发限流正确性、短信投递降级、风控/画像 fail-open、令牌 secret fail-fast。
- **高风险区**：① 令牌刷新/轮换/黑名单（多端槽隔离，误踢/重放）；② 短信五维限流（越限只封该维、CGNAT 不连坐、全局预算止血）；③ 登录安全 fail-open（不能把可用性押在旁路）；④ HRW 定向稳定性（节点增减仅 ~1/N 换首选）。

## 3. 功能用例（按子域分表）

### 3.1 统一登录（AuthServiceImpl.login / doAuthenticate）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-001 | P0 F | 有效账号，form 认证 | `POST /login` authType=form + 正确凭证 | 200；返回 `accessToken`+`refreshToken`+`wsEndpoint`；`needVerify` 缺省/false |
| AUTH-002 | P0 N | 有效账号 | form + 错误密码 | 抛 `AUTH_INVALID_CREDENTIALS(201401)`；失败审计 + 喷洒特征采集 |
| AUTH-003 | P0 F | 已发短信验证码 | `POST /login` authType=sms + 正确码 | 200 签发令牌；`MobileAuthenticationProvider` 通过 |
| AUTH-004 | P0 F | 二维码已授权且已签发临时密码 | authType=scan + qrCode + 临时密码 | 200；`QrScanAuthenticationProvider` 消费二维码 |
| AUTH-005 | P1 N | — | authType=未知值 | 抛 `AUTH_UNSUPPORTED_TYPE(201405)` |
| AUTH-006 | P1 N | 账号被禁用 | form 登录 | 抛 `AUTH_ACCOUNT_DISABLED(201403)`（Provider 层） |
| AUTH-007 | P1 B | — | Provider 抛非 `AuthenticationFailException` 的系统异常 | 归一为 `AUTH_AUTHENTICATION_FAILED(201402)`，error 日志带栈 |
| AUTH-008 | P2 F | 成功登录 | 观察日志/Micrometer | `auth.login` Timer 打点 outcome=success；日志不含 principal/credentials 明文 |
| AUTH-009 | P2 S | — | 抓登录请求日志 | 仅记录 `authType/deviceType/principalLength`，绝不打印手机号/密码 |

### 3.2 登录频率限制（enforceDualKeyFixedWindow，principal+IP 双维 10 次/5min）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-010 | P0 F | 同一 principal 连续 form 登录 | 5min 内第 10 次 | 放行（阈值内） |
| AUTH-011 | P0 B | 承上 | 5min 内第 11 次 | 抛 `AUTH_RATE_LIMITED(201431)`（principal 维超限） |
| AUTH-012 | P0 F | 同一 IP 不同 principal | 5min 内该 IP 第 11 次 | 抛 `AUTH_RATE_LIMITED`（IP 维超限，防撞库） |
| AUTH-013 | P1 C | 并发 20 个同 principal 登录 | 同时打入 | 计数原子（Lua INCR+首次 EXPIRE），恰好 ≤10 放行，其余被拒；无 TTL 丢失 |
| AUTH-014 | P2 B | form 且带 principal | 观察 | 限流与 tokenVersion 预取并发（`CompletableFuture.allOf`），不串行 |
| AUTH-015 | P2 D | 脚本返回 null/不足 2 元素 | 注入异常 | 保守抛 `AUTH_RATE_LIMITED` |

### 3.3 短信验证码——受理与消费（SmsServiceImpl）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-020 | P0 F | 滑块校验通过 | `GET /sms` | `allowSmsSend`→`checkSms`→`enqueue` 受理；返回 true；明文码不落存储（投递侧生成） |
| AUTH-021 | P0 F | 已存码（HMAC 存储） | `verifyAndConsume` 正确码同设备同 IP | 返回 `OK`，键被 `DEL`（一次性消费） |
| AUTH-022 | P0 N | 已存码 | 错误码 | `WRONG_CODE`（-1），`rc` 计数 +1 |
| AUTH-023 | P0 B | 错误码累计达 `maxRetry` | 再次错误 | `LOCKED`（-4），键删除，后续同码返回 NOT_FOUND；上抛 `AUTH_CAPTCHA_LOCKED(201430)` |
| AUTH-024 | P1 S | 码由设备 A 请求 | 设备 B 提交正确码 | `DEVICE_MISMATCH`（-2） |
| AUTH-025 | P1 S | 码由 IP1 请求 | IP2 提交正确码 | `IP_MISMATCH`（-3） |
| AUTH-026 | P1 N | 无对应键（过期/未发） | verify | `NOT_FOUND`（0） |
| AUTH-027 | P2 N | phone 或 code 空 | verify | 直接 `NOT_FOUND`，不查 Redis |
| AUTH-028 | P2 B | 存码 | 观察 Redis | key=`SMS_KEY_PREFIX+sha256(phone)`；HMAC=`sha256(code:phone, sign.secret)`；TTL=`smsCodeProperties.ttl` |
| AUTH-029 | P2 F | 有 MeterRegistry | verify 各结果 | `auth.sms.verify` Counter 按 result 打点 |

### 3.4 短信五维限流（allowSmsSend，单 Lua）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-030 | P0 F | 首次发送 | allowSmsSend | 返回 0 放行；各维度计数首次 EXPIRE |
| AUTH-031 | P0 B | 60s 内已发一次 | resendInterval 内再发 | code=2（重发过快，SET NX 占位）→ `AUTH_RATE_LIMITED` |
| AUTH-032 | P0 B | 手机号窗口达 `phoneLimit` | 窗口内 +1 | code=3；若 blockDuration>0 则种 `block:sms:phone`；`AUTH_RATE_LIMITED` |
| AUTH-033 | P1 B | 手机号日达 `phoneDailyLimit` | 当日再发 | code=4（成本护栏） |
| AUTH-034 | P1 S | 同 IP 多手机号 | IP 达 `ipLimit` | code=5；仅封 IP 维，**不连坐**其他号 |
| AUTH-035 | P1 S | 同设备多号 | device 达 `deviceLimit` | code=6 |
| AUTH-036 | P0 D | 全局日预算达 `globalDailyLimit` | 再发 | code=7；error 级「全局预算触顶」告警；被拒请求**不计入**全局计数（末尾才 INCR） |
| AUTH-037 | P1 B | clientIp/deviceId 缺失 | allowSmsSend | 该维上限传 0 停用，不把无标识请求算进同一计数器（避免误全局限流） |
| AUTH-038 | P0 F | 命中已有封禁标记 | allowSmsSend | code=1（blocked）直接拒 |

### 3.5 短信投递委托通知中心（SmsDeliveryGateway → im-push NotificationRpcService）

> 2026-08：渠道路由 / 故障转移 / 熔断 / outbox / 死信 / 发送记录整体迁至 im-push 通知中心 SMS 渠道
> （`push/notify/channel/sms/`，用例见 `docs/test/backend/im-push.md`）。im-auth 只保留码生成 / HMAC 存储 /
> 五维限流 / 风控闸门，投递经 Dubbo 委托，**im-auth 不再持有任何短信服务商凭证**。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-040 | P0 F | 限流/风控通过 | `sendMessage` | 顺序：`allowSmsSend` → `checkSms` → `generateAndStore`（先存 HMAC 码）→ `deliverCode` |
| AUTH-041 | P0 F | 委托命令 | 观察 `NotificationSendCommand` | templateCode=`verify.code`、channels=[SMS]、variables={code,minutes}、category=SECURITY、expireSeconds=码 TTL、context={scene=LOGIN,deviceId,clientIp}、idempotencyKey=`auth:sms:<uuid>`（每次唯一） |
| AUTH-042 | P0 F | 通知中心回 accepted | `sendMessage` | 返回 true，日志 `event=auth.sms action=accept status=queued requestId=` |
| AUTH-043 | P0 N | 通知中心未受理 / RPC 异常 / 空结果 | `sendMessage` | 抛 `SmsDeliveryException` → **删码** → `AUTH_SMS_ERROR(201500)`；绝不把未受理伪装成已受理 |
| AUTH-044 | P1 D | Dubbo 超时重试且首次已受理 | 通知中心回 `duplicated=true` | 按已受理处理（短信不会重复），不删码 |
| AUTH-045 | P1 F | im-push 未就绪 | 启动 im-auth | `@DubboReference(check=false)` 仍可启动，发码时才失败并告警 |

### 3.8 令牌签发/刷新/吊销（AuthTokenServiceImpl）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-070 | P0 F | 登录成功 | issueTokens | access(30min)+refresh(720h) 并行签发；写 meta 槽 `{userId}:{deviceId}`；异步落库 `ImAuthTokenPo`（存 hash 非原文） |
| AUTH-071 | P0 F | 持有有效 refresh | `GET /refresh/token`（`X-Refresh-Token`） | 返回新令牌对；版本校验通过 |
| AUTH-072 | P0 N | refresh 缺失 | refresh | 抛 `AUTH_TOKEN_IS_NULL(201410)` |
| AUTH-073 | P0 S | refresh 已被撤销（黑名单命中） | refresh | 抛 `AUTH_TOKEN_IS_INVALID(201411)` |
| AUTH-074 | P0 N | refresh 过期/签名非法 | refresh | 抛 `AUTH_TOKEN_EXPIRED(201412)` |
| AUTH-075 | P0 S | 改密后 tokenVersion 递增 | 用旧 refresh | 抛 `AUTH_TOKEN_VERSION_INVALID(201415)` |
| AUTH-076 | P1 S | reuseRefreshTokens=false（轮换模式） | refresh | 签新对 + 旧 refresh 入黑名单；不 del 整用户键（不误踢他端） |
| AUTH-077 | P1 F | reuseRefreshTokens=true | refresh | 复用 refresh、只换 access |
| AUTH-078 | P1 S | 请求 deviceId 与 meta 绑定不一致 | refresh | 抛 `AUTH_DEVICE_MISMATCH(201419)` |
| AUTH-079 | P0 C | 同账号双端 A/B 各自登录 | 各自 refresh | 按 `(userId,deviceId)` 独立槽，互不覆盖（`concurrentDevicesKeepIndependentRefreshableSlots`） |
| AUTH-080 | P0 F | 持 access/refresh | `GET /logout` | 二者入黑名单（SHA-256 键），返回 true；不清 meta 槽（TTL 自然过期，不误踢他端） |
| AUTH-081 | P1 N | 无任何 token | logout | 返回 false |
| AUTH-082 | P1 B | access 校验 | `isAccessTokenValid` | 黑名单/签名/userId/version 四关全过才有效 |

### 3.9 登录二次验证 & 登录安全（LoginSecurityServiceImpl / LoginAnomalyDetector）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-090 | P0 F | 首次登录（画像空） | form 登录 | 建档放行，不挑战（无基线，拦即误伤全体新用户） |
| AUTH-091 | P0 F | 已知设备已知区域 | 登录 | `PASS`，记录画像 |
| AUTH-092 | P0 F | 新设备且 verifyNewDevice=true | 登录 | `needVerify=true`+`verifyTicket`+`maskedMobile`；不签令牌；reason=NEW_DEVICE |
| AUTH-093 | P0 F | 已知设备但新省份 | 登录 | 触发挑战 reason=NEW_REGION |
| AUTH-094 | P1 D | 触发挑战但账号未绑手机号 | 登录 | 降级放行（记录+告警），不锁门外 |
| AUTH-095 | P1 D | IP 省级不可解析（内网/未收录） | 登录 | regionId=null，跳过异地判定（fail-open） |
| AUTH-096 | P0 F | 持 verifyTicket | `POST /login/verify/sms` → `POST /login/verify` 正确码 | 消费票据、`recordLogin`、签发完整 `LoginVo`（含端点） |
| AUTH-097 | P0 N | 无效/过期 ticket | verify | 抛 `AUTH_VERIFY_TICKET_INVALID(201428)` |
| AUTH-098 | P1 N | ticket 有效但码错 | verify | 抛 `AUTH_CAPTCHA_ERROR(201426)`；累计锁定 → `AUTH_CAPTCHA_LOCKED(201430)` |
| AUTH-099 | P1 D | Redis 抖动/评估异常 | assess | fail-open 返回 PASS 并告警（可用性优先） |
| AUTH-100 | P2 B | 画像设备数超 `maxKnownDevices` | 登录 | 按 `lastSeenAt` 淘汰最久未用（回归「新设备」语义，安全侧无损） |
| AUTH-101 | P1 F | 跨省 + 时间窗内 | ITDR 检测 | `impossibleTravel`=true；grade=HIGH，落审计 warn |
| AUTH-102 | P1 F | 同省/超窗/无历史 | ITDR | 不判不可能行程 |
| AUTH-103 | P1 F | 多次失败密码喷洒特征 | 登录失败 | `recordFailure` 采集；组合信号 grade=HIGH |
| AUTH-104 | P2 B | 单信号 / 无信号 | grade | MEDIUM / LOW |

### 3.10 滑块验证码（SliderCaptchaServiceImpl）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-110 | P1 F | — | `GET /slider/challenge` | 签发绑定手机号的一次性 challenge |
| AUTH-111 | P0 F | 有效 challenge+token | 发短信前 verify | Lua 消费 token 通过 |
| AUTH-112 | P0 S | 已用/伪造 token | verify | 拒绝（一次性、防重放） |
| AUTH-113 | P1 S | 轨迹签名非法 | verify | 拒绝 |
| AUTH-114 | P1 B | 轨迹过快（疑似脚本） | verify | 拒绝 |
| AUTH-115 | P2 D | captcha 关闭 | verify | 绕过 Redis 校验直接放行（配置态） |

### 3.11 二维码扫码登录（AuthServiceImpl QR）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-120 | P1 F | — | `GET /qrcode` | Redis `setIfAbsent` 3min，返回 Base64 图；状态 PENDING |
| AUTH-121 | P1 N | 同 qrCode 重复生成 | `GET /qrcode` | `setIfAbsent` 失败 → `AUTH_QRCODE_DUPLICATE(201421)` |
| AUTH-122 | P0 F | PENDING 二维码 | `POST /qrcode/scan` | 流转 AUTHORIZED，TTL 缩至 30s，绑定 userId |
| AUTH-123 | P1 N | 二维码不存在/过期 | scan | 返回状态 EXPIRED（不抛） |
| AUTH-124 | P1 N | 非 PENDING 态 | scan | 返回当前状态，拒绝重复授权 |
| AUTH-125 | P0 F | AUTHORIZED 且未签临时密码 | `GET /qrcode/status` | 签发一次性 6 位临时密码（20s），响应带 password |
| AUTH-126 | P1 B | 已签临时密码 | 再次 status | 不重复签发 |

### 3.12 长连接端点定向（ConnectEndpointDirector / applyConnectRouting）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-130 | P0 F | 多 broker 实例 | 同 userId 两次登录 | HRW 恒得同一首选 broker（`sameUserAlwaysGetsSamePreferredBroker`） |
| AUTH-131 | P1 F | 多用户 | direct | 用户分散于各 broker（负载均衡） |
| AUTH-132 | P0 F | 移除非首选 broker | direct | 首选保持稳定（仅 ~1/N 换首选） |
| AUTH-133 | P1 S | 灰度用户带 grayTag | direct | 只见同标签金丝雀节点；稳定用户剔除金丝雀 |
| AUTH-134 | P1 D | 有 grayTag 但无金丝雀节点 | direct | 回退稳定节点（灰度不打断服务） |
| AUTH-135 | P1 F | 匿名/无 userId | direct | 退化为随机打乱 |
| AUTH-136 | P1 F | 带 preferredRegion | direct | 同区节点排前，跨区作灾备 |
| AUTH-137 | P1 B | 节点连接数达容量 90% | direct | 饱和节点被排除；全饱和则保留原列表（fail-open 可用） |
| AUTH-138 | P0 B | 无任何合法公网 ws 端点且无兜底 | applyConnectRouting | 抛 `IllegalStateException`（不下发无效端点） |
| AUTH-139 | P1 S | 端点校验 | isValidPublicWsEndpoint | 仅 `ws/wss` + 有 host + 无 userInfo/query/fragment 才合法 |
| AUTH-140 | P2 F | 登录成功 | LoginVo | `wsEndpoint`+`wsFallbackEndpoints`+`clientConfig`（仅 CLIENT/BOTH scope）下发 |

### 3.13 修改密码（changePassword）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-150 | P0 F | 登录态，旧密码正确 | `PUT /password` | 改密成功；`evictByUserId`+`incrementVersion`（旧令牌全失效）+撤销当前会话 |
| AUTH-151 | P0 S | JWT userId ≠ 目标 userId | changePassword | 抛 `AUTH_NOT_ACCOUNT_OWNER(201406)` |
| AUTH-152 | P1 N | 旧密码错误 | changePassword | 抛 `AUTH_INVALID_CREDENTIALS(201401)` |
| AUTH-153 | P1 N | 新旧密码相同/为空 | changePassword | 抛 `AUTH_VALIDATION_INCOMPLETE(201400)` |
| AUTH-154 | P1 N | token 无效 | changePassword | 抛 `AUTH_TOKEN_IS_INVALID(201411)` |

### 3.14 风控闸门接入（AuthRiskGuard，详见 risk-domain/03）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AUTH-160 | P0 F | 登录风控决策=CHALLENGE/REVIEW | login（form） | `requiresChallenge`=true → 走二次验证（**不**抛 AUTH_RATE_LIMITED）。引用 RISK-GRD-010 |
| AUTH-161 | P0 F | 决策=THROTTLE/REJECT/BAN | login | `assertLoginAllowed` 抛 `AUTH_RATE_LIMITED(201431)`。引用 RISK-GRD-011 |
| AUTH-162 | P0 F | sms/scan 且决策=挑战档 | login | 非 form 路径直接抛 `AUTH_RATE_LIMITED`（无票据流） |
| AUTH-163 | P0 F | 短信风控命中拦截档 | `checkSms` | 抛 `AUTH_RATE_LIMITED`。引用 RISK-GRD-012 |
| AUTH-164 | P0 D | 风控 RPC 抛异常 | check | 5s 熔断窗口打开、返回 `DEGRADED(RECORD)` 放行，本地频控托底。引用 RISK-GRD-001/003 |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 验收 |
|---|---|---|---|
| AUTH-200 | P1 P | 登录热路径延迟 | `StopWatch` 分段（prepare/rateLimit/authenticate/risk/security/issueTokens/endpoints）；限流+版本预取并发；端点走本地缓存+异步刷新不阻塞主链路 |
| AUTH-201 | P0 C | 限流/验证码 Lua 原子性 | 高并发下计数与 TTL 无竞态（`SMS_ALLOW_SCRIPT`/`VERIFY_AND_CONSUME_SCRIPT`/`DUAL_KEY_WINDOW_INCR_SCRIPT` 单次 RTT 完成） |
| AUTH-202 | P0 S | JWT 密钥启动门禁 | prod 用默认 secret → fail-fast；非 prod 仅告警；强 secret 恒通过（`JwtSecretGuard`） |
| AUTH-203 | P0 S | 敏感信息不泄漏 | 日志无手机号/密码/验证码/token 原文；Redis 黑名单/画像键用 SHA-256/HMAC；ticket 内手机号仅服务端短 TTL |
| AUTH-204 | P1 D | 旁路故障不放大主链路 | 风控/画像/端点刷新/落库全部 fail-open 或异步，异常只告警 |
| AUTH-205 | P2 X | 老客户端兼容 | 不传 deviceFingerprint 时退化为 X-Device-Id；缺 clientConfig 键默认 true |

## 5. 现有自动化基线 + 缺口

**已存在**（`im-auth/im-auth-service/src/test/java/com/xy/lucky/auth`）：

| 测试类 | 覆盖 | 对应用例 |
|---|---|---|
| `sms/SmsDeliveryGatewayTest`（4） | 委托命令形状 / 幂等键唯一 / duplicated 视为受理 / 未受理与 RPC 异常抛出 | AUTH-041~044 |
| `service/impl/SmsServiceImplSendTest`（3） | 受理顺序与先存码 / 未受理删码转 201500 / 限流短路 | AUTH-040/043 |
| `security/anomaly/LoginAnomalyDetectorTest`（9） | 不可能行程 / 分级 LOW·MEDIUM·HIGH / principalHash | AUTH-101~104 |
| `security/config/JwtSecretGuardTest`（3） | prod fail-fast / 非 prod warn / 强 secret | AUTH-202 |
| `security/provider/QrScanAuthenticationProviderTest`（1） | 二维码一次性消费 | AUTH-004/122 |
| `service/impl/LoginSecurityServiceImplTest`（11） | 首登建档 / 已知设备 / 新设备挑战 / 新区域 / 不可解析区域 / 未绑手机降级 / 关闭 / 票据消费 / 无效票据 / 错码 | AUTH-090~098 |
| `service/impl/AuthTokenServiceMultiDeviceTest`（1） | 多端独立 refresh 槽 | AUTH-079 |
| `service/impl/SliderCaptchaServiceImplTest`（6） | 一次性 challenge / token 消费 / 重放拒绝 / 签名非法 / 过快 / 关闭绕过 | AUTH-110~115 |
| `service/impl/ConnectRegionResolverTest`（2） | 可信国家头解析 / 缺省回退 | AUTH-136 |
| `service/impl/ConnectEndpointDirectorTest`（8） | HRW 稳定 / 分散 / 移节点稳 / 灰度隔离与回退 / 匿名 / 区域优先 / 饱和排除 | AUTH-130~137 |

**P0/P1 缺口（建议补测）**：

- **P0** `AuthServiceImpl.login` 编排无单测：rateLimit→authenticate→risk→security→anomaly→issueTokens 的顺序与短路（尤其 AUTH-160~162 风控×挑战分叉、AUTH-002 失败审计）未覆盖。建议 Mockito 编排测。
- **P0** `AuthTokenServiceImpl` 刷新/轮换/黑名单主路径（AUTH-071~078）仅有多端槽 1 例；refresh 黑名单命中、版本失效、轮换后旧 refresh 入黑、设备绑定校验均无测。
- **P0** `RateLimitServiceImpl.allowSmsSend` 五维（AUTH-030~038）与 `enforceDualKeyFixedWindow`（AUTH-010~015）Lua 分支无测——需嵌入/容器 Redis 集成测。
- **P0** `SmsServiceImpl.verifyAndConsume` Lua 各返回码（WRONG_CODE/DEVICE_MISMATCH/IP_MISMATCH/LOCKED，AUTH-021~026）无测。
- **P1** `AuthRiskGuard` 熔断/降级（AUTH-164）无独立单测（风控册建议 RISK-GRD-001 为 P0）。
- **P1** `changePassword`（AUTH-150~154）、`logout`（AUTH-080/081）、`OAuth2Controller`（202xxx）无测。
- **P1** 二维码 scan/status 状态机（AUTH-120~126）除 Provider 消费外无 Service 层测。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 多方式登录编排 | AUTH-001~009 | 缺（建议补 `AuthServiceImplTest`） |
| 登录频控 | AUTH-010~015 | 缺（需 Redis 集成） |
| 短信码受理/消费 | AUTH-020~029 | `SmsServiceImplSendTest` 部分，verify Lua 缺 |
| 短信五维限流 | AUTH-030~038 | 缺 |
| 短信投递委托通知中心 | AUTH-040~045 | `SmsDeliveryGatewayTest`/`SmsServiceImplSendTest` ✓（渠道路由/outbox 见 im-push） |
| 令牌签发/刷新/吊销 | AUTH-070~082 | `AuthTokenServiceMultiDeviceTest` 部分 |
| 二次验证 & 登录安全 & ITDR | AUTH-090~104 | `LoginSecurityServiceImplTest`/`LoginAnomalyDetectorTest` ✓ |
| 滑块 | AUTH-110~115 | `SliderCaptchaServiceImplTest` ✓ |
| 二维码登录 | AUTH-120~126 | `QrScanAuthenticationProviderTest` 部分 |
| HRW 端点定向 | AUTH-130~140 | `ConnectEndpointDirectorTest`/`ConnectRegionResolverTest` ✓ |
| 改密 | AUTH-150~154 | 缺 |
| 风控闸门 | AUTH-160~164 | 引用 risk-domain/03（`AuthRiskGuard` 单测缺） |
| 非功能 | AUTH-200~205 | `JwtSecretGuardTest` ✓，余缺 |
