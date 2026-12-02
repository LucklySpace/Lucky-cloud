# im-push 测试方案（短码 PUSH）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `PUSH-<3位>`；优先级 P0–P3；类型 功能F/边界B/负向N/并发C/安全S/降级D/兼容X/幂等I/性能P。
> 风控接入（FILE_UPLOAD 等）不涉及本模块；离线推送本身无 RiskGuard。

## 1. 模块概览

- **职责**：把「用户离线时收到的消息/业务事件」经多厂商通道推达设备。消息服务只产生离线推送事件，本模块负责落库、按设备扇出、调用厂商 SDK、失败重试与去重。
- **关键组件**（真实类名）：
  - RPC 入口 `PushRpcServiceImpl`（`@DubboService`）：`registerDevice` / `unregisterDevice` / `triggerOfflinePush`。
  - MQ 入口（二选一，由 `lucky.im.mq.type` 决定，与发布方门控对称）：`OfflinePushEventListener`（`@RabbitListener` 队列 `im.push.offline.queue`，`rabbitmq` 模式）/ `KafkaOfflinePushEventListener`（`@KafkaListener` topic `im.push.offline`，`kafka` 模式，默认）；两者共用 `OfflinePushEventHandler` → `PushTaskService.enqueueOffline`。
  - 核心编排 `PushTaskServiceImpl`：`enqueueOffline`（去重+落库+异步分发）、`dispatch`/`deliver`（认领+设备扇出+状态收敛）、`dispatchDueRetries`（重试扫描）、`failOrRetry`（退避/终态）、`claimForDispatch`（乐观锁 CAS 认领）。
  - 重试调度 `PushRetryScheduler`（`@Scheduled(fixedDelay 30s)`）。
  - 投递策略 `PushDeliveryPolicyService`：用户偏好 / 会话静音 / 免打扰时段（时区感知）。
  - 通道 SPI `PushProvider`（`channel()`）：`ApnsPushProvider`（ES256 JWT）、`ApnsVoipPushProvider`、`FcmPushProvider`、`HuaweiPushProvider`、`XiaomiPushProvider` 及 `AdapterHttpPushProvider`（vivo/OPPO/魅族/荣耀/WebPush 的零覆写子类）。
  - `InvalidTokenClassifier`（厂商错误码 → 是否 token 失效）；`PushTokenCodec`（token AES 加解密，空密钥 fail-fast）。
  - 控制器：`PushDeviceController`（`/api/{version}/push/devices`）、`PushTaskController`（`/api/{version}/push/tasks`）、`PushProviderController`（`/api/{version}/push/providers`）。
- **枚举**（`im-push-rpc-api`）：`PushChannel`（APNS/APNS_VOIP/FCM/HUAWEI/XIAOMI/OPPO/VIVO/HONOR/MEIZU/WEB_PUSH/INTERNAL）、`PushTaskStatus`（PENDING/DISPATCHING/SENT/PARTIAL_SENT/SKIPPED/FAILED/CANCELED）、`PushResultStatus`（SENT/SKIPPED/FAILED/INVALID_TOKEN）、`PushCategory`（9 类）、`PushPriority`（HIGH/NORMAL）。
- **上下游依赖**：
  - 上游发布方 `im-message` 的 `DefaultOfflinePushService`（outbox 可靠桥）：按 `MessageBrokerPublisher.transport()` 选目标——rabbit → routing key `IM-PUSH-OFFLINE`；kafka → topic `im.push.offline`。
  - PostgreSQL（push_task / push_attempt / push_device / push_preference / push_template）；Redis（去重键 `im:push:dedup:*`）；RabbitMQ（`PushRabbitTopologyConfig`：DirectExchange + `im.push.offline.queue` + DLQ `im.push.offline.dlq`，仅 `rabbitmq` 模式声明）/ Kafka（`kafka` 模式消费 topic `im.push.offline`，group `im-push`）；Dubbo（`triggerOfflinePush` 同步入口、设备注册）。
- **对外契约**：Dubbo `PushRpcService`；HTTP `Result<PushSendResult>`（`accepted`/`skipped`）；返回码走通用 `ResultCode`（`UNAUTHORIZED`/`BAD_REQUEST`）。
- **关键开关**：`lucky.im.push.enabled`（**默认 false**，未开启时 `enqueueOffline` 直接 `skipped`）、`maxAttempts=3`、`dedupTtlSeconds=600`、`dispatchLeaseSeconds=120`、`retryScanLimit=200`、`tokenCryptoEnabled`、各 Provider 的 `enabled`/`dryRun`。

## 2. 测试策略（本模块）

- **单元**为主：状态机收敛（`deliver`/`failOrRetry`）、去重与「落库失败还坑」不变量、乐观锁认领 `claimForDispatch`、投递策略、厂商码分类、token 编解码——失效方式全是静默，必须单测锁定。
- **契约**：厂商 Provider 用 `MockWebServer` 起真 HTTP（把请求构造/鉴权/响应解析验到位）；RPC 出入参与枚举一致性。
- **集成**：Rabbit 消费 → 入队 → 落库 → DLQ；Redis 去重 TTL；重试扫描捞取条件。
- **高风险区（P0）**：① ~~kafka 传输下**无消费端**导致离线推送静默全丢~~ **已修**：补 `KafkaOfflinePushEventListener`（gated `kafka`/matchIfMissing），与 Rabbit 入口共用 `OfflinePushEventHandler` → `enqueueOffline`；两入口互斥门控，守卫见 PUSH-036；② 去重键与落库的原子边界（丢库或双推）；③ 认领 CAS 在多实例并发下不得重复投递；④ token 失效误判会**永久禁用设备**。

## 3. 功能用例（按子域分表）

### 3.1 受理与去重（`enqueueOffline`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-001 | P0 F | push.enabled=true，接收人 A/B 有启用设备 | RPC `triggerOfflinePush`（messageId=M1，receiverIds=[A,B]） | 为 A、B 各落一条 `push_task`（PENDING），返回 `accepted(firstTaskId)`，各触发异步分发 |
| PUSH-002 | P0 I | 同 PUSH-001，M1 已受理过 | 用相同 messageId 再次 `triggerOfflinePush` | 去重键 `im:push:dedup:M1:A/B` 命中，跳过，不新增任务；返回 `skipped("duplicated or invalid receivers")` |
| PUSH-003 | P0 N | push.enabled=false | `enqueueOffline` | 直接返回 `skipped("push disabled")`，不落库、不查 Redis |
| PUSH-004 | P1 N | 任意 | command=null 或 receiverIds 空 | 返回 `skipped("empty receivers")` |
| PUSH-005 | P1 B | receiverIds=["", " ", "A"] | 入队 | 空白 receiver 被跳过，仅 A 落库 |
| PUSH-006 | P0 I | messageId 为空 | 连发两次相同内容 | `buildDedupKey` 用随机 UUID，两次均落库（无 messageId 无法去重，属预期）|
| PUSH-007 | P0 N | `pushTaskMapper.insert` 抛异常 | 单接收人入队且落库失败 | 捕获后 `redisTemplate.delete(dedupKey)` 还坑并向上抛；保证 Rabbit 重投能再受理（不静默丢） |
| PUSH-008 | P1 F | 落库成功 | 观察去重键 | 落库成功后**不释放**去重键（避免 Rabbit 重投再插一条 → 双推） |
| PUSH-009 | P2 B | dedupTtlSeconds 配置为 0 | 入队 | `Math.max(1, ttl)` 兜底为 1s，仍能去重 |

### 3.2 分发与状态收敛（`dispatch` / `deliver`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-010 | P0 F | 任务 PENDING，A 有 2 个启用设备且 Provider 返回 SENT | 触发 `dispatch` | 两设备各记 `push_attempt`（SENT），任务收敛为 `SENT`，`sentTime` 写入 |
| PUSH-011 | P0 F | 设备无启用记录 | `deliver` | 任务收敛为 `SKIPPED`（reason=`no enabled device`），不调用 Provider |
| PUSH-012 | P0 F | 3 设备：2 成功 1 失败 | `deliver` | 有成功则不整体重投，收敛为 `PARTIAL_SENT`（reason=`some devices failed`）|
| PUSH-013 | P0 F | 所有 Provider 均失败且本任务此前无成功设备 | `deliver` | 走 `failOrRetry`（`all providers failed`），未耗尽次数 → PENDING+`nextRetryTime` |
| PUSH-014 | P1 F | Provider 返回 SKIPPED（策略拦截） | `deliver` | 计入 skipped，无 failed 时收敛 `SKIPPED`/`SENT`（依是否有成功）|
| PUSH-015 | P0 F | Provider 返回 INVALID_TOKEN | `deliver` | 记 attempt 失败并 `pushDeviceService.invalidate(deviceId, errorCode)` 禁用设备 |
| PUSH-016 | P0 I | 任务已有部分设备 SENT，重投 | 再次 `deliver` | `alreadySentDeviceIds` 过滤已成功设备，只对未发设备重发（设备级幂等）；全部已发则直接 `SENT` |
| PUSH-017 | P0 N | 认领后 `deliver` 抛异常 | 触发 | `dispatch` 收口调用 `failOrRetry`，任务不会永久停在 DISPATCHING |
| PUSH-018 | P1 B | 设备 channel 无对应 Provider | `sendOne` | 返回 `skipped("no provider for X")`，不抛错 |
| PUSH-019 | P2 F | Provider 调用耗时 >3000ms | `sendOne` | 记 WARN 耗时日志，结果正常返回 |

### 3.3 认领 CAS 与重试（`claimForDispatch` / `failOrRetry` / `dispatchDueRetries`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-020 | P0 C | 同一任务被两实例并发 dispatch | 两次调用 `claimForDispatch` | 只有一次 `update==1` 认领成功（CAS by `attemptCount` + 状态门），另一次放弃返回 |
| PUSH-021 | P0 F | attemptCount 已达 maxAttempts | `failOrRetry` | 写终态 `FAILED`（reason），不再退回 PENDING（否则重试永远捞不到 → 静默卡死） |
| PUSH-022 | P1 F | attempt=1,2 | `failOrRetry` | 退回 PENDING，`nextRetryTime = now + retryDelaySeconds`（15×attempt，封顶 300s） |
| PUSH-023 | P0 F | 存在 PENDING 且 nextRetryTime≤now | `dispatchDueRetries` | 捞起并 `dispatchAsync`，返回捞取条数 |
| PUSH-024 | P0 F | DISPATCHING 且 updateTime≤now−dispatchLeaseSeconds（卡死租约到期） | `dispatchDueRetries` | 被当作可回收任务重新捞起分发 |
| PUSH-025 | P1 B | PENDING 且 nextRetryTime 为 null（首投失败重扫） | `dispatchDueRetries` | `isNull(nextRetryTime)` 分支命中，可被捞起 |
| PUSH-026 | P2 B | 待重试任务超过 retryScanLimit | 扫描 | 受 `limit retryScanLimit` 约束，单轮不超上限，按 nextRetryTime 升序优先 |

### 3.4 投递策略（`PushDeliveryPolicyService`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-027 | P1 F | 用户无偏好记录 | `evaluate` | 返回 `allow()` |
| PUSH-028 | P1 F | 偏好 enabled=false | `evaluate` | `skipped("user disabled push")` |
| PUSH-029 | P1 F | 会话在 mutedSessionIds（JSON 数组或逗号串两种格式） | `evaluate` | `skipped("session muted")`，两种存储格式均识别 |
| PUSH-030 | P1 B | quietStart=22:00 quietEnd=07:00（跨零点），当前 23:00 | `evaluate`（按 preference/device 时区） | 命中免打扰 `skipped("quiet time")` |
| PUSH-031 | P2 B | quietStart==quietEnd | `evaluate` | 不视为静默窗口（返回不拦截） |
| PUSH-032 | P2 F | 存在 appCode 精确偏好 + default 偏好 | `findPreference` | 优先命中 appCode 精确记录，缺失回退 default |

### 3.5 消费入口与 MQ 拓扑（`OfflinePushEventListener` / `KafkaOfflinePushEventListener` / `OfflinePushEventHandler`）

> 共用语义由 `OfflinePushEventHandler` 承载并单测钉住（`OfflinePushEventHandlerTest`）：PUSH-033/034/035 的「解析→入队 / 脏数据丢弃 / 入队失败抛出」对两种传输一致，用发布方同一序列化路径 `JacksonUtils` 产出线格式验 producer↔consumer 契约（含 Duration ttl 秒数还原）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-033 | P0 F | 传输入口（Rabbit/Kafka 任一） | 投递合法 `OfflinePushCommand` JSON | `OfflinePushEventHandler` 反序列化并调用 `enqueueOffline`，任务落库 |
| PUSH-034 | P1 N | 收到脏数据（非法 JSON / 空串） | 消费 | 记 WARN，直接忽略（不抛，不重试，不进 DLQ） |
| PUSH-035 | P0 N | `enqueueOffline` 抛异常 | 消费 | 抛 `IllegalStateException` → 容器重试（Rabbit 经 `x-dead-letter-*` 进 `im.push.offline.dlq`；Kafka 经 `DefaultErrorHandler` 重试后跳过） |
| PUSH-036 | P0 D | **broker 配置为 kafka（默认）** | im-message 发布到 topic `im.push.offline` | **已修复**：`KafkaOfflinePushEventListener`（gated `kafka`/matchIfMissing）消费该 topic → 共用 `enqueueOffline`；`KafkaOfflinePushEventListenerTest` 反射守卫钉住「传输模式 × 消费端存在」：Kafka 入口消费 `im.push.offline` 且默认启用、Rabbit 入口 gated `rabbitmq`，两者互斥恰有其一 |

### 3.6 设备注册与后台端点

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-037 | P1 F | 登录用户 | `POST /push/devices/register`（带 `X-User-Id` 头，合法 platform/channel/token） | 注册/刷新设备成功 |
| PUSH-038 | P0 S | 缺 `X-User-Id` 头 | register/unregister | 返回 `ResultCode.UNAUTHORIZED`，不落库 |
| PUSH-039 | P1 B | unregister 传非法 channel | `DELETE /push/devices/unregister?channel=xxx` | 返回 `BAD_REQUEST("invalid push channel")`；channel 为空则注销该设备全部通道 |
| PUSH-040 | P1 F | 后台 | `POST /push/tasks/test` | 人工触发一条离线推送，用于验证 token/通道/客户端路由 |
| PUSH-041 | P0 S | 后台 | `GET /push/providers` | 只返回通道启用状态，**不**回传 appSecret/token/p8/service-account 内容 |

### 3.7 通道 Provider 与 token（契约）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-042 | P0 F | MockWebServer 模拟 APNs | `ApnsPushProvider.send` | 请求携带 ES256 签名的 provider token；2xx→SENT，410/BadDeviceToken→INVALID_TOKEN |
| PUSH-043 | P0 F | MockWebServer 模拟自建适配器 | `AdapterHttpPushProvider.send` | 契约字段、鉴权头、响应码映射正确（代表 vivo/OPPO/魅族/荣耀/Web） |
| PUSH-044 | P0 S | 华为文档化失效码 `80100000`/`80300007` | `InvalidTokenClassifier.isHuaweiInvalidToken` | 判失效为 true；OAuth/限流/报文类码（如 `80200001`/`80300013`）**不得**判失效（误判会永久禁用设备） |
| PUSH-045 | P0 F | tokenCryptoEnabled=true，有密钥 | `PushTokenCodec` 编码后解码 | 往返一致；密文带 `enc:v1:` 前缀 |
| PUSH-046 | P0 N | 密文损坏/不可解 | `decode` | 返回 null（**不**返回垃圾串），避免垃圾被当 token 发给厂商 |
| PUSH-047 | P0 S | tokenCryptoEnabled=true 且密钥为空 | 初始化/校验 | fail-fast 抛错，不使用硬编码兜底密钥 |
| PUSH-048 | P2 F | Provider `dryRun=true` | `send` | 只校验/记录报文，不真正触达终端 |
| PUSH-049 | P0 S | MapStruct `PushApiConverter` | `toCommand(registerRequest,userId)` / `toVo(po)` | userId/deviceId/token/appCode 等业务字段**原样**映射，只有 `tokenHash` 走 `@Named("maskHash")` 脱敏（历史事故：未加 @Named 时 maskHash 被套到所有 String 字段，设备入库全为 `****`，推送永远找不到设备）；守卫 `PushApiConverterTest` |

### 3.8 统一通知中心 SMS 渠道（`push/notify/channel/sms/`，登录验证码投递归口）

> 2026-08：im-auth 的短信子系统（多厂商 / 泳道路由 / 故障转移 / 熔断 / outbox / 死信 / 发送记录）整体迁入，
> **短信凭证全仓只在 im-push `lucky.im.notify.sms` 配一次**；im-auth 经 `NotificationRpcService`（模板 `verify.code`）委托发码。
> `NotificationRpcServiceImpl` 须在 `com.xy.lucky.push.rpc`（`@EnableDubbo` 只扫此包），否则不导出。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PUSH-050 | P0 F | SMS 渠道 enabled 且有服务商配置 | `NotificationService.send`（channels=[SMS]） | `SmsChannelSender.acceptInline()=true` → 编排层**同步**受理：入 outbox + 落 ACCEPTED 审计（scene/deviceId/clientIp 取自 `command.context`）→ `ChannelResult.accepted=1` |
| PUSH-051 | P0 N | outbox 入队失败（Redis 异常） | 同上 | 返回 `accepted=0 reason=outbox enqueue failed…`；幂等键被释放（调用方重试不误判重复） |
| PUSH-052 | P0 S | outbox.crypto-enabled=true | 观察 Redis 流字段 | 载荷（手机号/正文/变量含验证码）AES-GCM 密文（`enc:v1:`），Redis 无明文；密钥为空 → 渠道启用时启动 fail-fast |
| PUSH-053 | P0 F | 号码归一 | `PhoneNumbers.parse` | 裸号/`86…`/`+86…`/`0086…` 同 E.164，domestic=true；`+1…` 走国际链 |
| PUSH-054 | P0 F | 链首服务商未配置 / 失败 | `SmsRouter.send` | 未配置跳过；transient 失败 failover 下一家；返回成功服务商名 |
| PUSH-055 | P1 D | 真实服务商全不可用且 console 显式开启 | `SmsRouter.send` | 兜底 console（有真实服务商时绝不落 console） |
| PUSH-056 | P1 D | 服务商熔断 OPEN（`sms-<provider>`） | `SmsRouter.send` | 被跳过直落下一家 |
| PUSH-057 | P0 F | 阿里云/腾讯云 | 厂商模板映射 | 通知模板 code → `aliyun.templates`/`tencent.templates`；缺映射为 permanent 失败（转下一家）；腾讯参数按配置顺序取变量；签名向量确定性 |
| PUSH-058 | P0 F | worker 消费 | 成功 | `router.send` 成功 → 审计 SENT + ACK；outbox 归零 |
| PUSH-059 | P0 D | worker 消费 | 全链 transient 失败 | 指数退避重投至多 `max-attempts` 轮 → 死信 DLQ + 审计 DEAD(transient) |
| PUSH-060 | P0 N | worker 消费 | permanent 失败 / 载荷解不开 | 不重试，直接死信 + DEAD |
| PUSH-061 | P1 F | 任务超过 `expireSeconds`（如验证码 TTL） | worker | 不再外呼，EXPIRED 弃投进死信 |
| PUSH-062 | P1 D | 停机中 transient 失败 | worker | 不退避不判死，任务留 pending 由其它实例 `claimStale` 认领 |

### 3.9 四渠道端到端实测（2026-08-17，本地 local profile 真链路）

驱动 = im-system 后台 `POST /api/v1/im-admin/push/templates/test-send`（admin 登录）→ Dubbo → im-push 通知中心 → 渠道；对端全部真协议桩（不 mock 代码）：SMS generic-http 网关桩 / EMAIL 本地 SMTP 桩（AUTH PLAIN）/ PUSH 注册 OPPO 设备走适配器网关桩（须支持 chunked 请求体）/ INBOX 落 im_system_notice(+_user)。结果：SMS 桩收到中文渲染正文；EMAIL 桩收到 en-US HTML 邮件（主题+`<b>code</b>`）；PUSH 桩收到 `{channel:OPPO,token,title:系统通知,body,ttlSeconds}`，im_push_task/attempt=SENT；INBOX 落 `维护公告` 且 read_status=0；SMTP 宕机时 EMAIL 渠道记 `notify.email.fail`、RPC 仍受理（异步渠道尽力而为语义）。约束：INBOX 的 userId 须为 im_user 真实数字 ID（FK）。

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| PUSH-N01 | P0 C | 多实例并发重试扫描 | 同一任务不被两实例重复投递（CAS 认领 + 设备级幂等双保险） |
| PUSH-N02 | P0 D | Redis 不可用 | 去重失败不应导致主链路崩溃；须评估「去重旁路失效时是否可能双推」并给出降级判定 |
| PUSH-N03 | P1 P | 单任务多设备扇出 | 分发在 `pushDispatchExecutor` 线程池异步执行，不阻塞受理/RPC 线程 |
| PUSH-N04 | P1 D | 厂商 SDK 超时/异常 | 单通道异常被 `sendOne` 兜住转 FAILED，不影响同任务其它设备 |
| PUSH-N05 | P2 S | 日志与响应 | 不落 token 明文、不回传厂商密钥（注册日志只记 tokenLen） |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-push-service/src/test`）：
- `PushTokenCodecTest`——token 加解密往返、损坏返回 null、空密钥 fail-fast。
- `AdapterHttpPushProviderTest`（MockWebServer）——自建适配器契约与 HTTP 行为（代表 vivo/OPPO/魅族/荣耀/Web）。
- `ApnsPushProviderTest`（MockWebServer + 现生成 EC P-256 私钥签 JWT）——APNs 请求构造与鉴权。
- `InvalidTokenClassifierTest`——厂商失效码判定，重点覆盖误判方向。
- `PushTaskServiceImplTest`——`enqueueOffline` 去重、落库失败还坑、状态收敛（Mockito + `TableInfoHelper` 装配 MP 元数据）。
- `OfflinePushEventHandlerTest`——Rabbit/Kafka 共用入口语义：用发布方同一序列化路径 `JacksonUtils` 产出真实线格式（Duration ttl 秒数）能解析入队、脏数据静默丢弃、入队失败抛出让容器重试。
- `converter/PushApiConverterTest`（3）——PUSH-049 守卫。
- `notify/channel/sms/SmsRouterTest`（9）/`SmsChannelSenderTest`（6）/`SmsOutboxTest`（4）/`SmsDeliveryWorkerTest`（7）/`PhoneNumbersTest`（7）/`provider/SmsSignatureTest`（4）——SMS 渠道路由/受理/加密 outbox/重试死信/号码归一/厂商签名（PUSH-050~062）；`NotificationServiceTest` 补 acceptInline 与幂等键释放。
- `KafkaOfflinePushEventListenerTest`——PUSH-036 守卫：Kafka 入口消费 `im.push.offline`、转交共用 handler、默认（matchIfMissing）启用，且 Rabbit 入口 gated `rabbitmq` 与之互斥。

**缺口与补测建议**：
- ~~**P0（阻断级）**：kafka 传输下无 Kafka 消费端~~ **已修复**：补 `KafkaOfflinePushEventListener`（gated `kafka`/matchIfMissing）与 Rabbit 入口共用 `OfflinePushEventHandler` → `enqueueOffline`；两入口按 `lucky.im.mq.type` 互斥门控（与发布方 `KafkaMessageBrokerPublisher`/`RabbitMessageBrokerPublisher` 对称）；守卫测试 `KafkaOfflinePushEventListenerTest`（PUSH-036）。**剩余**：端到端 `@EmbeddedKafka` 真消费集成测试仍缺（本模块无 Spring 集成测试地基，需 Nacos/DB/Redis，暂以反射守卫 + handler 单测覆盖）。
- **P0**：`OfflinePushEventListener` 消费/脏数据/DLQ 的**端到端**集成测试缺失（PUSH-033~035，handler 语义已单测）——建议 Testcontainers RabbitMQ / `@EmbeddedKafka`。
- **P0**：`claimForDispatch` 并发认领（PUSH-020/N01）与 `dispatchDueRetries` 卡死租约回收（PUSH-024）缺并发/集成覆盖。
- **P1**：`PushDeliveryPolicyService` 免打扰跨零点/时区、会话静音两种存储格式（PUSH-029~032）无单测。
- **P1**：RPC `triggerOfflinePush` / 设备注册端点鉴权（PUSH-038）契约测试缺失。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 离线推送受理+去重 | PUSH-001~009 | `PushTaskServiceImplTest`（部分） |
| 分发/状态机/设备幂等 | PUSH-010~019 | 缺（补单测） |
| 认领 CAS + 重试退避 | PUSH-020~026 | 缺（补并发/集成） |
| 投递策略 | PUSH-027~032 | 缺 |
| MQ 消费（Rabbit/Kafka 共用入口） | PUSH-033~036 | `OfflinePushEventHandlerTest` + `KafkaOfflinePushEventListenerTest`（P0 kafka 消费端已补 + 守卫）；端到端 DLQ/真消费集成仍缺 |
| 设备注册/后台端点/密钥不外泄 | PUSH-037~041 | 缺 |
| 厂商 Provider + token | PUSH-042~048 | `ApnsPushProviderTest`/`AdapterHttpPushProviderTest`/`InvalidTokenClassifierTest`/`PushTokenCodecTest` |
| 非功能 | PUSH-N01~N05 | 缺 |
