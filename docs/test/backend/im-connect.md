# im-connect 测试方案（短码 CONN）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `CONN-<3位序号>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> 本模块含两套实现：`im-connect-springboot`（Java/Netty，本文主体）与 `im-connect-rust`（Rust 复刻，见 §5）。百万并发验收项参考既有压测结论（`docs/TUNING-GUIDE-4C8G-30W.md` 及 40w/50w 实测手记）。

## 1. 模块概览

- **职责**：WebSocket/TCP 长连接接入层——握手鉴权、连接建立、心跳保活与超时清理、在线路由注册与清理（`im:user:{uid}`）、上行业务消息接收与 broker 确认门控、下行消息扇出推送、多端在线管理与强制下线、单机百万并发过载保护。
- **关键组件**（真实类名，Pipeline 自前向后）：
  - 过载护栏：`ConnectionLimitHandler`（全局最大连接，`channelActive` 即拦，握手前）、`PerIpConnectionLimitHandler`（每 IP 并发 + 新建速率，环回放行）。
  - 鉴权：`AuthHandler`（WS 握手 / TCP 鉴权，token 取自 URL/`Authorization`/Cookie/proto/json；`JwtUtil` 校验；绑定 `userId`/`deviceType`/`clientIp` attr；`ensurePostAuthPipeline` 移除握手超时+自身、注入后续 handler、注册心跳时间轮）。
  - 登录：`LoginHandler`（`REGISTER(200)` 下放虚拟线程 `loginVirtualExecutor`）、`LoginProcess`（同组互斥顶号 + `updateRedisRegistration` + `recordKnownDeviceSlot` + `REGISTER_SUCCESS(209)`）、`UserChannelMap`（本地 channel 映射，按 `DeviceGroup` 互斥）。
  - 心跳：`HeartBeatHandler`+`HeartBeatProcess`（`HEART_BEAT_PING(206)`，token 缓存/临期重校验）、`HeartbeatTimeoutWheel`（512 槽全局时间轮，替代 per-connection IdleStateHandler）、`RouteHeartbeatBatcher`（Redis TTL 续期 pipeline 批处理，非阻塞入队）。
  - 路由：`UserRouteStore`（`im:user:{uid}` CAS/Lua，2 次往返）、`UserRouteLock`（per-user 分布式锁 RMW，降级 lockless）、`ChannelCleanupHelper`（断连清理：合并 + CAS 重试 + brokerId 守卫 + TTL 兜底）、`DeviceChangeNotifier`。
  - 上行：`ClientInboundMessageHandler`（上行类型门控、身份注入、频控前置）、`UpstreamRateLimiter`（每连接令牌桶）、`InboundMessageDispatcher`（会话亲和分片 + 有界队列）、`ClientUpstreamMessageProcessor`（`publishConfirmed` → confirm 门控 `ACK(300)`/`SEND_FAILED(304)`）。
  - 下行：`DownlinkProcess` 及 `message/process/impl/*`（`SingleMessageProcess`/`GroupMessageProcess`/`ForceLogoutProcess(104)`/`ReadCursorProcess(211)`/`SendFailedProcess(304)`…）、`MessageBrokerPublisher`（`RabbitMQService`/`KafkaMessageBrokerService`）。
  - 服务/生命周期：`AbstractRemoteServer`（多端口绑定）、`NettyEventLoopFactory`（epoll/NIO）、`CapacityPreflight`（启动容量预检）、`NacosRegistrationService`/`ConnectLoadPublisher`、`ConnectShutdownLifecycle`（优雅关闭顺序）。
- **上下游依赖**：Redis（`im:user:{uid}` 注册表、`im:active:users:`、`im:sync:slots:`）、MQ（RabbitMQ/Kafka：上行发布 + 下行消费）、Nacos（注册 WS 端点元数据供 im-auth 定向）、`JwtUtil`（JWT 校验，无 DB 依赖）。
- **对外契约**：WebSocket/TCP 线协议（`IMessageWrap` 信封 + `IMessageProto`）。消息码（真实 `IMessageType`）：`REGISTER(200)`/`REGISTER_SUCCESS(209)`/`HEART_BEAT_PING(206)`/`FORCE_LOGOUT(104)`/`NOT_LOGIN(106)`/`ACK(300)`/`SEND_FAILED(304)`/`READ_CURSOR_UPDATED(211)`/`SINGLE_MESSAGE(1000)`/`GROUP_MESSAGE(1001)`/`VIDEO_MESSAGE(1002)`/`GROUP_OPERATION(1005)`/`MESSAGE_OPERATION(1006)`。上行门控类型集 `UPSTREAM_TYPES`={SINGLE, GROUP, VIDEO, GROUP_OP, MSG_OP, ACK}。

## 2. 测试策略（本模块）

- **单元**（主力）：Handler 分支（登录卸载/心跳续期/鉴权提取）、路由 CAS 清理规则、上行确认门控、令牌桶、分片分发、容量预检、时间轮续期。Netty `EmbeddedChannel` 驱动。
- **契约**：注册表线格式（`RegistryWireFormatTest`：loginTime 恒字符串不带类型包裹）、上行路由键落在声明的绑定内、confirm→ACK 语义。
- **集成**：真实 Redis 路由 CAS/锁降级；MQ 往返（Rabbit confirm/return）。
- **压测/非功能**：单机 30w/40w/50w 连接（`goload`/`im-connect-loadtest`）、心跳洪流、清理队列吞吐、epoll 依赖、容量帽。
- **高风险区**：① 断连路由清理（多端多节点：只清本端本分组，绝不跨节点误删 → 否则残留 driver 致下行投死端丢消息）；② 上行确认门控（未 confirm 绝不回 ACK，否则客户端误判送达丢消息）；③ 顶号并发（同组第二连接替换踢旧，stale closeFuture 不误踢新连接）；④ 百万并发护栏（连接帽/每 IP/心跳批处理/epoll，任一缺失即被拖垮）。

## 3. 功能用例（按子域分表）

### 3.1 连接建立与握手鉴权（AuthHandler / 握手超时 / ConnectionLimit / PerIp）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-001 | P0 F | 有效 JWT，WS 握手 | `GET /ws?token=...` 升级 | 鉴权通过，绑定 userId/deviceType/clientIp attr，注入后续 handler，移除握手超时 + AuthHandler 自身 |
| CONN-002 | P0 N | 无 token / 非法 token | 握手 | HTTP 401 + 关闭；TCP 直接 close（快速失败） |
| CONN-003 | P1 F | token 在 Cookie 中（其他 cookie 之后） | 握手 | 正确提取 token（`tokenCookieCanAppearAfterOtherCookies`） |
| CONN-004 | P1 N | 缺 token cookie | 握手 | 返回 null → 鉴权失败（`missingTokenCookieReturnsNull`） |
| CONN-005 | P1 F | TCP proto/json 双协议 | 上行首帧 | 按 `protocol` 配置优先解析，失败回退另一种 |
| CONN-006 | P1 S | 经可信网关（trustProxyHeaders=true） | 带 XFF/X-Real-IP | 取首跳真实 IP 绑定 clientIp；直连（false）不采信代理头防伪造 |
| CONN-007 | P0 B | 握手期无后续帧 | 建连后空闲 | `handshake-timeout` 读超时触发关闭；鉴权后该超时被移除，改由心跳时间轮治理 |
| CONN-008 | P0 B | 全局连接达 `maxConnections` | 新连接 channelActive | 立即 close（握手/鉴权之前），计数 closeFuture 精确 -1；`maxConnections=0` 不限制（`ConnectionLimitHandlerTest`） |
| CONN-009 | P1 S | 单 IP 并发/新建速率超阈值（直连） | 洪水连接 | `PerIpConnectionLimitHandler` 拒绝；环回地址（反代回源）放行交边缘治理 |
| CONN-010 | P1 D | distinct 源 IP 超 `maxTrackedIps` | 疑似伪源洪水 | 新 IP 直接拒绝（跟踪表防内存 DoS），竞态只少计放行（fail-open） |

### 3.2 登录注册与多端管理（LoginHandler / LoginProcess / UserChannelMap）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-020 | P0 F | 鉴权通过 | 发 `REGISTER(200)` | 卸载到虚拟线程执行（阻塞 Redis 不占 EventLoop，`registerMessage_isOffloadedToVirtualThread`）；绑定 channel + 写 `im:user:{uid}` + 回 `REGISTER_SUCCESS(209)` |
| CONN-021 | P1 F | 非 REGISTER 消息 | 上行 | 保持在 EventLoop 顺序透传（`nonRegisterMessage_passesThroughOnEventLoop`） |
| CONN-022 | P0 N | 登录并发达上限 | REGISTER 洪流 | `RejectedExecutionException` → 快速拒绝 + close（限频告警） |
| CONN-023 | P0 F | 同组已有连接（顶号） | 同 deviceGroup 第二连接登录 | 替换并踢旧连接（`sameGroup_secondChannel_replacesAndKicksOld`） |
| CONN-024 | P0 C | 顶号竞态 | 旧连接 closeFuture 迟到 | 不误踢新连接（`staleCloseFuture_doesNotEvictNewChannel`） |
| CONN-025 | P1 F | 单端设备语义 | 登录 | 踢掉其他分组连接（`singleDevice_kicksOtherGroups`） |
| CONN-026 | P1 F | 多端不同分组 | 各端登录 | 共存（`multiDevice_differentGroups_coexist`） |
| CONN-027 | P1 F | 末端连接断开 | removeByChannel | 移除用户键（`removeByChannel_lastChannel_removesUserKey`） |
| CONN-028 | P2 F | 登录写 Redis 期间连接已断 | — | 补偿 `cleanupRouteAsync`，不留僵尸路由 |
| CONN-029 | P2 C | 高并发建/断连churn | 压测 | 映射一致、无泄漏（`concurrentChurn_isConsistent_andLeakFree`） |

### 3.3 心跳与超时清理（HeartBeatHandler / HeartBeatProcess / HeartbeatTimeoutWheel）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-040 | P0 F | 在线连接 | 任意有效入站帧 | 续期心跳时间轮；`HEART_BEAT_PING` 走 `HeartBeatProcess` |
| CONN-041 | P0 B | 超 `heartBeatTime` 无帧 | 时间轮 tick | 判定超时，dispatch 回其 EventLoop 执行清理（`expiredConnectionIsDispatchedBackToItsEventLoop`） |
| CONN-042 | P1 P | 百万连接 | 续期 | 复用单一 state + 单一 scheduled entry，不产生百万定时对象（`renewReusesOneStateAndOneScheduledEntry`） |
| CONN-043 | P1 F | token 远未临期 | 心跳 | 用缓存过期时间跳过重解析（`farFromExpiryUsesCachedTimestampWithoutParsingToken`/`sameTokenWithinWindowSkipsRevalidation`） |
| CONN-044 | P0 S | token 临期/被换/失效 | 心跳 | 临期或变更触发重校验；失效返回 null → 关闭（`changedTokenTriggersRevalidation`/`invalidTokenReturnsNull`） |
| CONN-045 | P1 D | Redis 抖动 | 心跳续期入队 | `RouteHeartbeatBatcher` 非阻塞入队，队满/失败交路由 TTL 兜底，不阻塞 EventLoop（`refreshShouldBeNonBlockingAndProcessedByWorker`） |
| CONN-046 | P1 P | 大量心跳 | 续期 | pipeline 批量提交、均匀合并为一次 pipeline（`shouldPipelineAllRouteExpirations`/`workerShouldCoalesce...`） |

### 3.4 路由注册与清理（UserRouteStore / UserRouteLock / ChannelCleanupHelper）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-060 | P0 F | 注册表存在 | CAS 写回 | 旧值匹配才写入并保留 PTTL；不匹配返回 0 需重算（`UserRouteStore`） |
| CONN-061 | P1 B | 键无 TTL(-1)/无键(-2) | CAS | 回落默认 TTL，杜绝写成永不过期僵尸键 |
| CONN-062 | P0 F | 末个 driver 断开 | 清理 | 剔除后无 driver → 整键删除（`末个driver剔除后_整键删除`） |
| CONN-063 | P0 S | 多端连不同节点，本端断开 | 清理 | 不动他节点 driver（brokerId 守卫，绝不跨节点清理，`跨节点多端_本端断开_不动他节点driver`/`断开端driver属于他节点_跳过清理`） |
| CONN-064 | P0 F | 同分组顶替登录已写新 driver | 断开旧 | 保留 Redis driver（分组仍活跃，`同分组仍在线_顶替登录_不动Redis`） |
| CONN-065 | P0 F | 本分组离线、他端在线 | 清理 | 仅剔除本分组 driver 并保留 TTL（`本分组离线_他端在线_仅剔除本分组driver并保留TTL`） |
| CONN-066 | P0 C | timeout/exception/handlerRemoved/closeFuture 并发到达 | — | `CLEANUP_STARTED` CAS 保证 Redis 清理只执行一次（`重复清理同一连接_内存与Redis都只执行一次`） |
| CONN-067 | P1 C | 重连风暴 | 同键重复提交 | 合并（脏标记），不丢意图（`coalescesRepeatedSubmissions`/`doesNotLoseIntentArrivingDuringExecution`）；不跨设备分组合并 |
| CONN-068 | P0 D | 清理队列满 | 提交被拒 | 回滚占位（键不永久卡死）+ 交路由 TTL 兜底（`releasesSlotWhenRejected`） |
| CONN-069 | P1 D | CAS 持续冲突（高频改写） | 清理 | 重试 3 次仍冲突则放弃、交 TTL 兜底（不徒增 Redis 压力） |
| CONN-070 | P1 F | RMW under lock | UserRouteLock | 抢到锁串行执行并释放；未抢到降级 lockless 仍执行；Redis 故障降级仍执行（`UserRouteLockTest`） |
| CONN-071 | P1 F | 剔除后仍有端 | 清理 | `DeviceChangeNotifier` 在 CAS 成功后通知其余端设备变更（读到已剔除的注册表） |
| CONN-072 | P2 X | 注册表线格式 | 读写 | loginTime 恒写为纯字符串、不带类型包裹；null 保持 null（`RegistryWireFormatTest`，防跨序列化器坑） |

### 3.5 上行接收与确认门控（ClientInboundMessageHandler / UpstreamRateLimiter / Dispatcher / Processor）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-090 | P0 F | 已登录 | 上行 `SINGLE_MESSAGE` | broker 确认后回 `ACK(300)`（`brokerConfirmed_repliesAck`）——**未确认前不回 ACK** |
| CONN-091 | P0 F | 上行投递未被 broker 确认 | 上行 | 回 `SEND_FAILED(304)`「消息发送失败，请重试」（`brokerNotConfirmed_repliesSendFailed`） |
| CONN-092 | P0 S | 未登录/身份失效 | 上行业务帧 | 回 `NOT_LOGIN(106)` + close |
| CONN-093 | P0 S | 客户端伪造 fromId/brokerId metadata | 上行 | 服务端权威覆盖 metadata.fromId=userId，清 token（`clientCannotOverrideTrustedSenderMetadata`） |
| CONN-094 | P1 D | 单连接超频 | 高频上行 | 令牌桶超频丢弃 + 回 `SEND_FAILED`，**不断连**、**不碰 MQ**（`overRateLimit_repliesSendFailed_withoutTouchingMq`） |
| CONN-095 | P1 D | 分片队列满 | 上行 | 立即拒绝回 `SEND_FAILED`（`dispatcherRejected...`/`fullQueueRejectsImmediately`） |
| CONN-096 | P0 F | 同会话多条上行 | 分发 | 会话亲和分片内保持发布顺序（`sameConversationKeepsPublishOrderWithinShard`） |
| CONN-097 | P1 F | VIDEO_MESSAGE(1002) | 上行 | 直投 im-live（不经 im-message），与分区无关（`videoMessageRoutesToLiveRegardlessOfPartitioning`） |
| CONN-098 | P1 X | 上行分区 | 路由键 | partition-enabled/count 须与 im-message 一致；路由键落在声明绑定内（`everyRoutingKeyFallsInsideDeclaredBindings`）；同会话双向共用一分区 |
| CONN-099 | P2 F | 令牌桶 | tryAcquire | 起满→耗尽拒绝、按时间比例补充、封顶容量、每 channel 隔离、rate≤0 关闭（`UpstreamRateLimiterTest`） |
| CONN-100 | P2 F | 分片调度 | dispatch | 关闭时调用者线程处理、开启异步、空闲分片零 CPU、shard/queue 参数收敛（`InboundMessageDispatcherTest`） |

### 3.6 下行扇出与强制下线（DownlinkProcess / ForceLogoutProcess / MessageBrokerPublisher）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-120 | P0 F | 目标用户在本节点多端 | 下行 | 向每个 writable channel **恰好一次** push（`fansOutExactlyOnePushToEachWritableChannel`） |
| CONN-121 | P1 F | payload 带 targetDeviceGroup | 下行 | 只投该设备槽（`routesToSingleDeviceSlotWhenTargetDeviceGroupPresent`） |
| CONN-122 | P1 B | ids 空/null | 下行 | 空操作（`doesNothingWhenIdsEmpty/Null`） |
| CONN-123 | P1 D | 某 channel 不可写/未激活/无 channel | 下行 | 跳过该端但继续 push 其他端；单端 push 异常被隔离不外抛（`skipsNonWritableChannelButPushesWritableSibling` 等） |
| CONN-124 | P0 F | broker 无可路由队列（NO_ROUTE） | publishConfirmed | 尽管有 ack 仍 complete false（`unroutableMessage_completesFalseDespiteAck`）；下行 outbox/重试/转离线在 im-message 侧裁决，connect 推送尽力而为 |
| CONN-125 | P1 F | broker ack/nack/异常/空参 | publishConfirmed | ack→true、nack→false、同步异常→立即 false、空参→false（`RabbitMQServiceTest`） |
| CONN-126 | P0 F | 强制下线指令 | `FORCE_LOGOUT(104)` | push 104 后 flush 再 close（`shouldPush104ThenCloseAfterFlush`）；channel 不在本节点/未激活则跳过 |
| CONN-127 | P1 F | 多端用户设备变更 | DeviceChangeNotifier | 广播到该用户所有 broker；无端时跳过；发布失败被吞（登录永不因此中断，`shouldSwallowPublishFailureSoLoginNeverBreaks`） |

### 3.7 断线重连（跨 §3.1/3.2/3.4 组合）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| CONN-140 | P0 F | 用户断线后重连同节点 | 重新握手+REGISTER | 顶号替换旧连接、重写注册表、恢复下行；旧连接清理不误删新 driver |
| CONN-141 | P1 F | 重连到不同节点（HRW 定向 + 网关亲和） | 重连 | 旧节点清理只剔本端本分组、新节点写入新 driver，最终注册表一致（配合 im-auth 定向、网关 Redis 绑定优先） |
| CONN-142 | P1 F | 重连后拉离线补发 | 触发 replay（im-message） | connect 作为下行消费者按会话 sequence 有序推达，不丢不乱序 |
| CONN-143 | P2 D | 重连风暴 | 大量断连+重连 | 清理合并 + CAS + TTL 兜底吸收，注册表最终收敛（监控 `getRejected/Coalesced/CasConflictGiveups/PendingCleanupCount`） |

## 4. 非功能（百万并发相关）

| ID | 优先级/类型 | 关注点 | 验收 |
|---|---|---|---|
| CONN-160 | P0 P | 单机连接容量 | 4C7G 单机 30w 可行（实测 299,985 在线、2235 万次心跳 0 积压 0 拒绝）；4c8g 达 50w（30 端口、护栏 8192、容量帽 520000）；40w 不适用于 4C7G |
| CONN-161 | P0 D | epoll 原生传输 | Linux + `Epoll.isAvailable()` 走 epoll，否则回退 NIO；**生产 Linux 必须点亮 epoll（netty-all 缺 native `.so` 会静默回退 NIO）**（`NettyEventLoopFactory`） |
| CONN-162 | P0 C | 启动容量预检 | fd 预算（连接+预留）/堆预算（每连接估算）不足即 fail-fast 拒绝监听；50w+ 强制 Linux native epoll（`CapacityPreflightTest`：`rejectsInsufficientFileDescriptors`/`rejectsInsufficientHeapOrMissingEpoll`/`acceptsOneMillionWhen...`） |
| CONN-163 | P0 B | 连接护栏 | 全局连接帽 + 每 IP 帽在握手前拦截，防 OOM/fd 耗尽把节点整体拖垮 |
| CONN-164 | P1 P | 心跳批处理 | 心跳续期从 EventLoop 剥离、pipeline 批提交、非阻塞入队；队满交 TTL 兜底 |
| CONN-165 | P1 P | 多端口绑定 | 端口保持配置顺序；空/非法/重复端口 fail-fast（`AbstractRemoteServerTest`）；源端口搜索摊薄（多端口） |
| CONN-166 | P1 D | 优雅关闭顺序 | 先停网络+后台任务、再停基础设施（`ConnectShutdownLifecycle`），避免关闭期路由脏写 |
| CONN-167 | P2 F | 注册元数据 | 注册 WS 端口不写动态连接指标（负载快照由 `ConnectLoadPublisher` 独立发布，`NacosRegistrationServiceTest`） |
| CONN-168 | P1 S | JacksonUtil 反序列化安全 | 注册表 JSON 解析防注入/类型滥用（`JacksonUtilSecurityTest`） |

## 5. 现有自动化基线 + 缺口

**已存在**（`im-connect/im-connect-springboot/src/test/java/com/xy/lucky/connect`）：

| 测试类 | 覆盖 | 对应用例 |
|---|---|---|
| `netty/AuthHandlerTest`（2） | Cookie token 提取 / 缺失 | CONN-003~004 |
| `netty/LoginHandlerTest`（2） | REGISTER 虚拟线程卸载 / 非 REGISTER 透传 | CONN-020~021 |
| `netty/ConnectionLimitHandlerTest`（3） | 超限拒绝 / closeFuture -1 / 0=不限 | CONN-008 |
| `netty/ClientInboundMessageHandlerTest`（5） | confirm→ACK、未确认→SEND_FAILED、超频/满队拒绝不碰 MQ、伪造 metadata 覆盖 | CONN-090~095 |
| `netty/process/impl/HeartBeatProcessTest`（7） | token 缓存/临期/变更/失效重校验 | CONN-043~044 |
| `netty/service/HeartbeatTimeoutWheelTest`（2） | 续期复用单 state、超时回 EventLoop | CONN-041~042 |
| `netty/service/ChannelCleanupHelperTest`（8） | 末端删键、跨节点不误删、顶替不动、仅剔本分组、单次清理 | CONN-062~066 |
| `netty/service/ChannelCleanupCoalesceTest`（4） | 合并、不丢意图、不跨分组合并、拒绝释放占位 | CONN-067~068 |
| `netty/service/CapacityPreflightTest`（3） | 百万接受 / fd 不足 / 堆或 epoll 不足拒绝 | CONN-162 |
| `netty/service/RouteHeartbeatBatcherTest`（3） | pipeline 续期、非阻塞、合并 | CONN-045~046 |
| `netty/service/DeviceChangeNotifierTest`（5） | 多端广播、业务通知、无端跳过、吞异常、空 userId | CONN-071,127 |
| `netty/service/ConnectShutdownLifecycleTest`（1） | 关闭顺序 | CONN-166 |
| `netty/service/AbstractRemoteServerTest`（2） | 端口顺序 / 非法端口 fail-fast | CONN-165 |
| `netty/service/RegistryWireFormatTest`（3） | loginTime 字符串 / null / round-trip | CONN-072 |
| `redis/UserRouteLockTest`（4） | 锁 RMW / lockless 降级 / Redis 故障降级 | CONN-070 |
| `channel/UserChannelMapTest`（7）+`UserChannelMapStressTest`（1） | 顶号替换、stale 不误踢、单端踢组、多端共存、并发 churn | CONN-023~027,029 |
| `limiter/UpstreamRateLimiterTest`（7） | 令牌桶起满/耗尽/补充/封顶/突发/隔离/关闭 | CONN-099 |
| `message/inbound/InboundMessageDispatcherTest`（8） | 分片保序、满队拒绝、高并发一次处理、空闲零 CPU、参数收敛 | CONN-096,100 |
| `message/inbound/ClientUpstreamRoutingKeyTest`（4） | 路由键落在绑定内、双向同分区、分区关退回单队列、VIDEO 直投 live | CONN-097~098 |
| `message/process/impl/DownlinkProcessTest`（9） | 每 writable channel 恰一次、按槽推、空 ids、跳过不可写/未激活、异常隔离 | CONN-120~123 |
| `message/process/impl/ForceLogoutProcessTest`（4） | 104 后 close、不在本节点/未激活跳过 | CONN-126 |
| `mq/RabbitMQServiceTest`（5） | ack/nack/unroutable/异常/空参 confirm 语义 | CONN-124~125 |
| `nacos/NacosRegistrationServiceTest`（1） | 注册不写动态指标 | CONN-167 |
| `utils/JacksonUtilSecurityTest`、`MessageUtilsTest`、`ProtoMessageMapperTest`、`MachineCodeUtilsTest`、`EncodedDownlinkTest` | 序列化安全/编解码/机器码/预编码下行 | CONN-168 |
| `loadtest/*`（`NettyMaxOnlineTest`/`WsLoadTest`）、`goload/`、`im-connect-loadtest/` | 单机最大在线/压测 | CONN-160 |

**P0/P1 缺口（建议补测）**：

- **P0** `AuthHandler` 主鉴权路径（CONN-001/002/007：WS 握手成功/失败、握手超时移除时机、trustProxyHeaders 真伪 IP）除 Cookie 提取外无覆盖——建议 `EmbeddedChannel` 补 handshake 集成测。
- **P0** `PerIpConnectionLimitHandler`（CONN-009/010：每 IP 并发/速率、环回放行、maxTrackedIps）无专项单测。
- **P0** `LoginProcess` 完整链路（CONN-028：登录中断连的补偿清理、`recordKnownDeviceSlot`）无单测（现仅测 LoginHandler 卸载）。
- **P1** `UserRouteStore` CAS/TTL 边界（CONN-060/061）无独立单测（间接由 `ChannelCleanupHelperTest` 覆盖）。
- **P1** 断线重连端到端（CONN-140~143：跨节点重连注册表收敛、重连风暴指标）建议纳入版本回归压测脚本。
- **P1** epoll 生产依赖门禁（CONN-161）：CapacityPreflight 仅在 ≥50w 时强制 epoll，30w~50w 区间的 NIO 回退无告警门禁，建议补启动断言/监控。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 连接建立/握手鉴权 | CONN-001~010 | `AuthHandlerTest`/`ConnectionLimitHandlerTest` 部分；主鉴权/每 IP 缺 |
| 登录注册/多端 | CONN-020~029 | `LoginHandlerTest`/`UserChannelMapTest`(+Stress) ✓；LoginProcess 补偿缺 |
| 心跳/超时清理 | CONN-040~046 | `HeartBeatProcessTest`/`HeartbeatTimeoutWheelTest`/`RouteHeartbeatBatcherTest` ✓ |
| 路由注册/清理 | CONN-060~072 | `ChannelCleanupHelperTest`/`ChannelCleanupCoalesceTest`/`UserRouteLockTest`/`RegistryWireFormatTest` ✓；UserRouteStore 单测缺 |
| 上行接收/确认门控 | CONN-090~100 | `ClientInboundMessageHandlerTest`/`UpstreamRateLimiterTest`/`InboundMessageDispatcherTest`/`ClientUpstreamRoutingKeyTest` ✓ |
| 下行扇出/强制下线 | CONN-120~127 | `DownlinkProcessTest`/`ForceLogoutProcessTest`/`RabbitMQServiceTest`/`DeviceChangeNotifierTest` ✓ |
| 断线重连 | CONN-140~143 | 缺（建议压测脚本） |
| 百万并发/非功能 | CONN-160~168 | `CapacityPreflightTest`/`AbstractRemoteServerTest`/`ConnectShutdownLifecycleTest`/`loadtest` ✓；epoll 门禁部分 |

---

### 附：im-connect-rust 变体

`im-connect-rust` 是同职责的 Rust 复刻实现，测试口径可复用本文用例（CONN-xxx），但落到 Rust 单测/集成：已干掉全局 `Mutex<RouteStore>`（Redis 串行化头号瓶颈）、缓冲握手、`TCP_NODELAY`、`panic=unwind`、修复心跳轮 unregister 双减 bug、栈上帧头、Nacos 优雅注销，零 clippy/fmt 告警、8 个单测绿。若两实现并行演进，路由清理（CONN-060~072）、上行确认门控（CONN-090~091）、心跳（CONN-040~044）三组核心不变量须在两侧口径一致。
