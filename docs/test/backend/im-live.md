# im-live 测试方案（短码 LIVE）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md) 六节结构。用例编号 `LIVE-<3位>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 幂等 I / 性能 P。
> 风控接入（`CallStartRiskGuard` 闸门语义）只在本册引用，深度见 [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md)。

## 1. 模块概览

- **职责**：实时音视频通话服务——1:1 通话权威状态机、信令编排、准入控制、CDR 归档、通话记录消息回写；媒体面仅 LiveKit（SRS/WHIP-WHEP 已移除，仅存注释）。Netty 承载 `/live` WebSocket 信令。
- **关键组件**（`im-live-service/src/main/java/com/xy/lucky/live/`）：
  - 状态机：`call/CallSession`（会话级 `State` + 参与者级 `ParticipantState`，`callId`/`seq` 防乱序）、`call/CallSessionManager`（唯一裁决入口，`sessions.compute(roomId)` 串行）、`persistence/CallSnapshot`。
  - 信令：`call/CallSignalRouter`（`route(IMVideoMessage)`）、`call/CallStateBroadcaster`（推 710 帧）、`mq/CallSignalUpstreamListener`（Kafka/Rabbit 两实现）、`mq/LiveDownlinkPublisher`。
  - 准入/风控：`call/CallAdmissionGuard`、`call/CallStartRiskGuard`（scene `CALL_START`）、`room/CallRoomAuthorizer`。
  - 媒体：`livekit/LiveKitTokenProvider`、`livekit/LiveKitSecretGuard`、`media/MediaSessionService`（`PROVIDER="livekit"`）、`media/MediaSession`。
  - 多实例：`call/CallParticipantRegistry`（Redis 外置参与者，跨实例读）、`call/CallMediaEventBus`（Kafka 回环 / Rabbit 直调）。
  - Netty：`netty/LiveAuthHandler`（JWT 握手鉴权）、`netty/LiveChatServerHandler`（join/leave/signal/update/heartbeat）、`netty/service/codec/{MessageDecoder,MessageEncoder}`。
  - 持久化：`persistence/CallRecordArchiver`、`persistence/CallResultResolver`、`persistence/CallMessageNotifier`、`persistence/CallRecordMessageWriter`、`persistence/CallRecordSequenceRedis`。
- **上下游依赖**：Redis（`im:user:disabled`、禁言 `im:mute:u:*`/`im:mute:p:*`、在线注册 `im:user:*`、参与者 `im:live:call:participants:{roomId}`）；Dubbo（黑名单/好友/CDR/风控）；MQ（Kafka/Rabbit 上下行）；LiveKit 媒体服务器。
- **对外契约**：信令承载于 `IMessageType.VIDEO_MESSAGE(1002)` 的 `body.type`，取 `IMCallSignalType`：`START_AUDIO_CALL(700)`、`START_VIDEO_CALL(701)`、`ACCEPT(702)`、`REJECT(703)`、`CANCEL(704)`、`FAILED(705)`、`HANGUP(706)`、`CANDIDATE(707)`、`OFFLINE(708)`、`RINGING(709)`（振铃回执）、`CALL_STATE(710)`（权威状态下行）、`STATE_SYNC(711)`、`SWITCH_TO_VOICE(712)`。权威状态帧 `IMCallState`（type=710）。受理结果 `CallControlAck`（`ok/not_found/ended/illegal_state/forbidden/busy/rejected`）。通话结果 `IMCallResult`：`COMPLETED(0)/CANCELED(1)/REJECTED(2)/NO_ANSWER(3)/FAILED(4)/BUSY(5)`。通话记录消息 `IMessageContentType.CALL_RECORD(600)`。拒绝→回推 `IMessageType.SEND_FAILED(304)`。

## 2. 测试策略（本模块）

- **单元（主力）**：`CallSessionManager` 状态转移全矩阵（含竞态、超时、忙线、幂等）；`CallResultResolver` 结果映射；`CallStartRiskGuard`/`CallAdmissionGuard`/`CallRoomAuthorizer` 闸门；`CallStateBroadcaster` 重试。Mockito + `sessions.compute` 串行语义。
- **契约**：信令码 `IMCallSignalType` 与线协议（`IMCallState` STATE_* / Participant 常量）；`CallControlAck` 码；`IMCallResult` 码；`CALL_RECORD(600)`。三端（桌面/移动）线协议逐字对齐。
- **集成/E2E**：Netty `/live` 握手鉴权 + join 授权 + 信令扇出；Kafka 多实例亲和；LiveKit token 签发。
- **高风险区**：① 状态机竞态（cancel vs accept、忙线、重拨眩光）；② `seq`/`callId` 防乱序；③ 准入/授权 fail-closed（join 授权）vs 准入 fail-open（可用性优先）；④ 多实例亲和（Kafka key=roomId，Rabbit 单实例）；⑤ LiveKit 密钥生产 fail-fast；⑥ 拒绝→SEND_FAILED 的竞态区分（正常竞态不回推）。

## 3. 功能用例（按子域分表）

### 3.1 权威状态机（`CallSessionManager` / `CallSession`）

会话级 `State{INVITING,RINGING,ESTABLISHING,ACTIVE,ENDED}`；参与者级 `ParticipantState{INVITED,RINGING,ACCEPTED,CONNECTING,CONNECTED,LEFT,REJECTED,TIMEOUT}`。构造：caller→ACCEPTED，callee→INVITED。所有转移在 `sessions.compute(roomId)` 临界区串行（首写者胜）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-001 | P0 F | A、B 好友在线 | start→ringing→accept→onMediaJoined(双)→hangup | 幸福路径：INVITING→RINGING→ESTABLISHING→ACTIVE→ENDED；`answerTime` 记录，CDR status=0 |
| LIVE-002 | P0 F | 会话 ACTIVE | 任一方 `HANGUP` | `finish(COMPLETED)`，广播 ENDED（endReason=0），归档 CDR，回写通话记录消息 |
| LIVE-003 | P0 F | 会话 ESTABLISHING | `HANGUP` | 结果 `CANCELED` |
| LIVE-004 | P0 C | 主叫 cancel 撞被叫 accept | 并发 | `compute` 串行，首写者胜；败者收 `CODE_ENDED`/`CODE_ILLEGAL_STATE`（正常竞态，不回推 SEND_FAILED） |
| LIVE-005 | P0 F | 被叫振铃 | `RINGING(709)` by callee | INVITING→RINGING；非被叫上报 → `CODE_FORBIDDEN`（"仅被叫可上报振铃"）；重复幂等 |
| LIVE-006 | P0 F | 被叫接听 | `ACCEPT(702)` by callee | RINGING/INVITING→ESTABLISHING，启动 connect 超时；非被叫 → `CODE_FORBIDDEN`；重复 accept 幂等 `ok()` |
| LIVE-007 | P1 N | 会话已 ACTIVE | 再 `ACCEPT` | `CODE_ILLEGAL_STATE`（"当前状态不可接听"） |
| LIVE-008 | P0 F | 接通前 | 被叫 `REJECT(703)` | ENDED(REJECTED)；非被叫拒 → `CODE_FORBIDDEN` |
| LIVE-009 | P0 F | 接通前 | 主叫 `CANCEL(704)` | ENDED(CANCELED)；ACTIVE 时 cancel → COMPLETED；非主叫 → `CODE_FORBIDDEN` |
| LIVE-010 | P0 N | 已有进行中会话 | 再 `START` 同房 | `CODE_BUSY`（"已有进行中的通话"） |
| LIVE-011 | P0 N | 主叫已在别的通话 | START | `CODE_BUSY`（caller busy，`activeRoomByUser` putIfAbsent 竞争失败） |
| LIVE-012 | P0 F | 被叫忙线（含振铃中） | START | 建瞬时会话立即 ENDED，`IMCallResult.BUSY`（与被叫端本地忙线自动回拒对齐） |
| LIVE-013 | P1 N | 参与者非法（caller==callee 等） | START | `CODE_FORBIDDEN`（"参与者不合法"） |
| LIVE-014 | P0 F | 振铃超时 35s（`ring-timeout-ms:35000`） | 无人接 | `onRingTimeout` → `NO_ANSWER`，ENDED |
| LIVE-015 | P0 F | 接通超时 15s（`connect-timeout-ms:15000`） | accept 后媒体未会合 | `onConnectTimeout` → `FAILED` |
| LIVE-016 | P1 F | 双方媒体会合 | onMediaJoined 双方 CONNECTED | `promoteIfAllConnected` → ACTIVE，记 `answerTime` |
| LIVE-017 | P1 F | 通话中切语音 | `SWITCH_TO_VOICE(712)` | mediaType 降级为 voice，不改会话 State |
| LIVE-018 | P1 C | 两并发 accept（被叫多端） | 并发 | 单一 reservation，仅一路成功 |
| LIVE-019 | P2 F | ENDED 后 | tombstone 保留 `ended-retention-ms:60000` | 60s 内迟到意图收 `CODE_ENDED`，之后 `CODE_NOT_FOUND` |
| LIVE-020 | P2 F | 重拨眩光（双方都已在房） | START | 发起即接通，不再等 accept |

### 3.2 callId / seq 防乱序（`CallStateBroadcaster` / `IMCallState`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-030 | P0 F | 每次转移 | `broadcastState` | `seq` 单调 `++`（每转移仅 bump 一次），710 帧发全体参与者 |
| LIVE-031 | P0 F | 客户端收到乱序帧 | seq ≤ 已应用 | 帧被丢弃（客户端按 seq 去重） |
| LIVE-032 | P0 F | 同 roomId 连续两通 | 第二通 START | 新 `callId`（UUID），seq 各自起算；客户端按 callId 重置游标 |
| LIVE-033 | P1 F | `syncState(711)` | 状态同步 | 重发当前帧**不 bump seq**（`sendStateTo`） |
| LIVE-034 | P1 D | 推 710 瞬时失败 | 网络抖动 | 同 seq 有界重试，max `state-push-max-attempts:3`，delay `state-push-retry-delay-ms:300`×attempt |
| LIVE-035 | P1 D | 目标离线 | 推 710 delivered=false | 不重试（离线尽力而为）；失败绝不回灌状态机 |

### 3.3 信令路由（`CallSignalRouter`）

`route(IMVideoMessage)` 按 `IMCallSignalType.fromCode(type)` 分发；`requestId = messageTempId ?? messageId`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-040 | P0 F | 新呼叫 | `START_AUDIO_CALL(700)` / `START_VIDEO_CALL(701)` | 依次跑 `admissionGuard.rejectReason` → `riskGuard.rejectReason`，通过则 `start(...,voice/video)` |
| LIVE-041 | P0 F | 已有会话的控制信令 | ACCEPT/REJECT/CANCEL/HANGUP | 跳过准入直达状态机（准入只管新呼叫） |
| LIVE-042 | P1 F | 子信令 | `CANDIDATE(707)`/`OFFLINE(708)`/`CALL_STATE(710)` | `route` 返回 null（忽略，不入状态机） |
| LIVE-043 | P0 S | 上行 body 自带 fromId | 任意信令 | fromId 取自 wrap 元数据（`fromId`/`fromUserId`），**绝不信 body** |
| LIVE-044 | P0 F | 准入/风控拒绝 | START 被拒 | `CallControlAck.rejected(CODE_REJECTED, reason)` → 上行监听器推 `SEND_FAILED(304)` 给主叫（`CallSignalFailure{requestId,originalCode=1002,reason}`） |

### 3.4 准入控制（`CallAdmissionGuard`）

`rejectReason(callerId, calleeId)`：可用性优先，所有 Redis/Dubbo 失败 fail-open。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-050 | P0 S | 主叫在 `im:user:disabled` | START | 拒："账号已被禁用，无法发起通话" → CODE_REJECTED |
| LIVE-051 | P0 S | 双向任一拉黑 | START | 拒："对方已拒收，无法发起通话" |
| LIVE-052 | P0 S | 非好友 | START | 拒："对方不是您的好友，无法发起通话" |
| LIVE-053 | P1 S | 全局禁言 `im:mute:u:{uid}` 或私聊禁言 `im:mute:p:{from}:{to}` | START | 拒："当前会话已被禁言，无法发起通话" |
| LIVE-054 | P1 D | Redis/Dubbo 不可达 | START | fail-open 放行（可用性优先，只约束新呼叫） |

### 3.5 房间加入授权（`CallRoomAuthorizer` / `LiveChatServerHandler`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-060 | P0 S | p2p 房间参与者 | WS `join` | `canJoin` 通过后签发 mediaSession；外人/无会话 → "forbidden" + 关连接（fail-closed） |
| LIVE-061 | P0 S | 群房间成员 | join `call-group-{gid}` | 群成员放行；非成员/已退群拒；服务失败 fail-closed |
| LIVE-062 | P1 N | 非法 roomId（非数字/空） | join | 拒绝 |
| LIVE-063 | P1 F | 成员 | WS `signal`/`update` | 仅广播给其他成员（排除自己）；非成员信令被丢弃 |

### 3.6 Netty 信令线协议（`LiveAuthHandler` / codec）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-070 | P0 S | 无 token | WS 握手 `/live` | 返回真实 `401 UNAUTHORIZED` 并关闭 |
| LIVE-071 | P0 S | 伪造 token | 握手 | JWT 校验失败 → 401 |
| LIVE-072 | P0 F | 合法 token（query `token`/`accessToken` 或 `Authorization: bearer`） | 握手 | 绑定可信 `live.userId`，重写 URI 为 `/live`（剥 query 过严格路径匹配），移除鉴权 handler |
| LIVE-073 | P1 F | `GET /metrics` | 握手前 | 短路到 Prometheus 抓取（先于鉴权） |
| LIVE-074 | P1 S | 客户端上报 userId | `channelRead0` | 用可信 `USER_ID_ATTR` 覆盖，拒客户端自报 id |
| LIVE-075 | P1 B | 畸形 JSON 帧 | 发送坏帧 | `MessageDecoder` 丢弃 + 记日志，**不关连接** |
| LIVE-076 | P1 D | 心跳空闲 | 两次 idle | 第一次发探测，第二次关闭（`HEARTBEAT_PENDING`）；`heartbeat`→回 `heartbeat_ack` |

### 3.7 LiveKit 媒体（`LiveKitTokenProvider` / `LiveKitSecretGuard`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-080 | P0 F | api-key/secret 已配 | `issue(roomId,userId,name)` | HS256 JWT，含 `video` grant（roomJoin/canPublish/canSubscribe），房名归一 `im-call-{room}`（>128 走 SHA-256 短哈希），`exp=now+max(60,ttl)` |
| LIVE-081 | P0 N | api-key/secret 空 | issue | `requireConfigured` 抛 `IllegalStateException` |
| LIVE-082 | P0 S | prod profile + 公开/弱密钥（`secret` 或已知泄露值/空） | 启动 `@PostConstruct verify` | `LiveKitSecretGuard` 抛 `IllegalStateException("[FATAL][SECURITY]...")`，**阻断启动**（fail-fast） |
| LIVE-083 | P1 S | 非 prod + 公开密钥 | 启动 | 仅 `log.warn`，不阻断 |
| LIVE-084 | P2 F | — | `MediaSessionService.issue` | `PROVIDER="livekit"`，返回 `MediaSession{livekit:{serverUrl,room,token,expiresAt}}`；WHIP/WHEP/SRS 仅注释无代码路径 |

### 3.8 多实例亲和（`CallParticipantRegistry` / `CallMediaEventBus` / MQ）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-090 | P0 F | Kafka 模式 | 上行信令 key=roomId | 同 roomId 恒落同分区/同实例状态机（分区亲和） |
| LIVE-091 | P1 D | Kafka 通话中 rebalance | 分区迁移 | 进行中通话内存态留旧实例，新意图 `not_found`，靠超时/TTL 收敛；新呼叫不受影响 |
| LIVE-092 | P1 F | Rabbit 模式 | — | 无分区亲和 → 单实例（`DirectBus` 进程内直调 `onMediaJoined/onMediaLeft`） |
| LIVE-093 | P1 F | 跨实例读参与者 | `ownsRoom`/`isParticipant` | 回退查 Redis `im:live:call:participants:{roomId}`（Set，TTL 6h），Redis 失败 fail-open |
| LIVE-094 | P2 F | 媒体面事件 | Kafka `CODE_MEDIA_JOINED(79101)`/`CODE_MEDIA_LEFT(79102)` | 回环到上行 topic（key=roomId 保序），最终进 `onMediaJoined/onMediaLeft` |

### 3.9 CDR / 通话记录消息（`CallResultResolver` / `CallMessageNotifier` / `CallRecordMessageWriter`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-100 | P0 F | 会话 ENDED | 状态机传显式 `endResult` | `CallMessageNotifier.notifyCallEnded(snapshot, explicitResult)`；null 时回退 `CallResultResolver.resolve` |
| LIVE-101 | P1 F | peak≥2 | resolve | `COMPLETED`；未接通按离开原因优先级：REJECT→REJECTED、DISCONNECT→FAILED、TIMEOUT→NO_ANSWER、发起人 CANCEL/HANGUP→CANCELED、否则 NO_ANSWER；null→FAILED |
| LIVE-102 | P1 F | 单聊/群 | 回写消息 | 单聊 `SINGLE_MESSAGE(1000)` / 群 `GROUP_MESSAGE(1001)`，内容类型 `CALL_RECORD(600)`；经 `CallRecordMessageWriter` 自持久化（用共享 seq 脚本 + Leaf id，绕开 im-message） |
| LIVE-103 | P2 D | 归档失败 | `CallRecordArchiver.archive` 异步 | 仅 warn，不影响通话结束 |

### 3.10 通话风控闸门（`CallStartRiskGuard`）——引用

`rejectReason(callerId, calleeId, mediaType)`：scene `CALL_START`，拦截动作 → 返回 "通话发起过于频繁，请稍后重试"，router 映射 `CODE_REJECTED` → 上行推 `SEND_FAILED(304)`；RPC 失败 5s 熔断 fail-open。**频控/降级用例见 [`risk-domain/03`](../risk-domain/03-guards-integration.md) RISK-GRD-019，本册不重复。**

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LIVE-110 | P1 F | 风控判 THROTTLE/BAN | START | `rejectReason` 非空 → CODE_REJECTED → SEND_FAILED 回主叫 |
| LIVE-111 | P1 D | 风控服务挂 | START | 熔断 fail-open 放行（通话不被旁路故障阻断） |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| LIVE-120 | P0 C | 状态机并发安全 | 所有转移经 `sessions.compute(roomId)` 串行，竞态首写者胜（LIVE-004/018） |
| LIVE-121 | P0 S | 信令身份不可伪造 | fromId 取 wrap 元数据 / userId 取 WS 可信属性（LIVE-043/074） |
| LIVE-122 | P0 S | 加入授权 fail-closed vs 准入 fail-open | join 授权失败即关连接；准入依赖失联放行（LIVE-060/054） |
| LIVE-123 | P0 S | 生产密钥门禁 | prod 弱密钥阻断启动（LIVE-082） |
| LIVE-124 | P1 D | 下行尽力而为 | 710/记录推送失败不回灌状态机、离线不重试（LIVE-035/103） |
| LIVE-125 | P1 F | 多实例正确性 | Kafka 亲和保证同房同实例；Rabbit 单实例（LIVE-090/092） |
| LIVE-126 | P2 X | 三端线协议 | `IMCallSignalType`/`IMCallState`/`IMCallResult` 码与桌面/移动逐字对齐 |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-live-service/src/test/java/com/xy/lucky/live/`）：

| 测试类 | 覆盖 |
|---|---|
| `call/CallSessionManagerTest` | 状态机全覆盖：幸福路径、active/establishing hangup、cancel-vs-accept 双向竞态、角色守卫、忙线(live/caller/callee)、reject 后重发、syncState 不 bump seq、switchToVoice、并发被叫单 reservation、start 失败释放 reservation、振铃/接通超时、媒体先于 start 的在场回填 |
| `call/CallSignalRouterTest` | 新呼叫过准入→start；准入拒(无会话)；风控拒(无会话)；已有会话控制信令跳准入直达状态机 |
| `call/CallStartRiskGuardTest` | THROTTLE 拒并带 subject；BAN 拒；ALLOW 放行；不可解析主叫跳过；风控失联 fail-open 触发熔断 |
| `call/CallStateBroadcasterTest` | 瞬时失败同帧重试至成功；永久失败止于上限；离线目标不重试 |
| `livekit/LiveKitSecretGuardTest` | prod 公开/弱密钥 fail-fast；非 prod 公开仅 warn；强密钥任意 profile 通过 |
| `media/MediaSessionServiceTest` | 无 provider adapter 签发 LiveKit session |
| `netty/LiveAuthHandlerTest` | 无 token→401+关；伪造→401；合法→握手绑可信 userId；网关 `accessToken` 参数接受 |
| `netty/LiveChatServerHandlerSignalTest` | 非成员 SIGNAL 丢弃；成员 SIGNAL 广播他人排除自己；非成员 UPDATE 丢弃 |
| `netty/LiveMetricsConfigTest` | Prometheus 抓取暴露 JVM + 通话指标 |
| `persistence/CallMessageNotifierTest` | 有对端加入判 completed；按客户端离开原因(cancel/reject/timeout/disconnect)解析未接通 |
| `persistence/CallRecordMessageWriterTest` | writeSingle 共享 seq 持久化并投递双方；缺会话时创建 |
| `persistence/CallResultResolverTest`（10） | peak≥2 completed；主叫接通前 cancel/hangup→canceled；reject→rejected；振铃超时→no-answer；接通前 disconnect→failed；normal/unknown→no-answer；任一 reject 优先；disconnect 胜 timeout；null→failed |
| `room/CallRoomAuthorizerTest` | p2p 参与者放行/外人拒/无会话拒；群成员放行/裸 groupId 兼容/非成员/退群拒；服务失败 fail-closed；非数字/空拒 |
| `room/CallRoomManagerTest` | 1:1 关闭归档；对端未加入 no-answer；群房 roomId 推断；断开移除+记原因；恰好归档一次；重加换 channel+旧断开忽略；同 channel 换房离旧；关闭后加入起新；leave 非成员 no-op；leave 后重加重开 CDR 段 |

**覆盖缺口与补测建议**：

- **P1**：多实例亲和（LIVE-090~094）**无自动化**——Kafka key=roomId 分区亲和、rebalance 收敛、`CallParticipantRegistry` 跨实例读、`CallMediaEventBus` 回环码 79101/79102，建议补集成测试（嵌入 Kafka）。
- **P1**：`LiveKitTokenProvider` 的 JWT 结构/grant/房名归一（LIVE-080/081）当前仅密钥守卫有测——补 token claims 与 room 归一单测。
- **P2**：`CallStateBroadcaster` 的 seq 单调/不重复语义（LIVE-030~033）已有重试测，建议补 seq bump 次数断言。
- **P2**：`CallSignalRouter` 的 SEND_FAILED 回推链路（LIVE-044）跨上行监听器，建议补 `CallSignalUpstreamListener` 单测（CODE_REJECTED→304）。
- **P2**：codec（`MessageDecoder` 坏帧不断连，LIVE-075）建议补单测。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 状态机幸福路径 + 竞态 | LIVE-001~004/018 | `CallSessionManagerTest` |
| 角色守卫 + 忙线 | LIVE-005~013 | `CallSessionManagerTest` |
| 振铃/接通超时 | LIVE-014/015 | `CallSessionManagerTest` |
| callId/seq 防乱序 | LIVE-030~035 | `CallStateBroadcasterTest`（重试）；seq 断言待补 |
| 信令路由 + 身份不可伪造 | LIVE-040~044 | `CallSignalRouterTest`；SEND_FAILED 链路待补 |
| 准入控制 | LIVE-050~054 | （经 `CallSignalRouterTest` 间接）；建议补 `CallAdmissionGuardTest` |
| 加入授权 fail-closed | LIVE-060~063 | `CallRoomAuthorizerTest` + `LiveChatServerHandlerSignalTest` |
| Netty 握手鉴权 | LIVE-070~076 | `LiveAuthHandlerTest`；心跳/坏帧待补 |
| LiveKit 密钥 fail-fast | LIVE-082/083 | `LiveKitSecretGuardTest` |
| LiveKit token 结构 | LIVE-080/081 | **缺，待补** |
| 多实例亲和 | LIVE-090~094 | **缺，待补** |
| CDR 结果映射 + 记录消息 | LIVE-100~103 | `CallResultResolverTest` + `CallMessageNotifierTest` + `CallRecordMessageWriterTest` |
| 通话风控闸门 | LIVE-110/111 | `CallStartRiskGuardTest` + risk-domain RISK-GRD-019 |
