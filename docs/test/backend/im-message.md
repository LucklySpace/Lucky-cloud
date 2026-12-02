# im-message 测试方案（短码 MSG）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `MSG-<3位序号>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> 风控接入（`MessageRiskGuard`/`MessageRiskFeatures`）用例只引用 [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md)，本册不重复其闸门矩阵。

## 1. 模块概览

- **职责**：消息核心链路——单聊/群聊发送（幂等去重、序号分配、会话视图回写）、消息操作（撤回/编辑/正在输入）、历史增量拉取、敏感词过滤、发送闸门（禁用/关系/禁言/群成员策略/风控）、下行分发与 outbox 可靠性、离线补投、通知投递。**不连库**，所有持久化经 Dubbo（`im-database`）。
- **关键组件**（真实类名）：
  - 控制器：`MessageController`（`/api/{version}/message/**`），可信身份取网关注入 `IMConstant.USER_ID_HEADER`（`X-User-Id`）。
  - RPC：`MessageDubboServiceImpl`（`sendSingleMessage`/`sendGroupMessage`/`sendGroupAction`/`pushRealtimeToUser`）、`NotificationDubboServiceImpl`。
  - 核心编排：`MessageServiceImpl`（发送/撤回/编辑/历史）、`DefaultMessageLifecycleOrchestrator`（分发/在线路由/离线/ACK/重试/outbox 恢复）。
  - 发送闸门：`UserStateGuard`（`im:user:disabled`）、`RelationshipGuard`（好友/黑名单，Dubbo）、`MuteService`（单聊/群禁言）、`GroupMemberPolicyGuard`（`im:group:policy:{gid}:{uid}`）、`MessageRiskGuard`+`MessageRiskFeatures`（风控）。
  - 幂等/序号：`SendDedupStore`（关档模式 `im:msg:dedup:{fromId}:{tempId}` SETNX）、`SessionSequenceAllocator`（段式块分配）、`SessionSequenceRedis`（baseline sentinel）、`PrivateMessageIdBuffer`（本地 ID 预取）。
  - 会话视图：`ChatViewCoalescer`（单聊 delta 合并刷写）、`ChatViewAsyncUpdater`（群异步）。
  - 敏感词：`BlockSensitiveWordFilter`（拦截库，命中拒发）、`SensitiveWordFilter`（`@Primary` 脱敏库）、`SensitiveWordHitRecorder`/`SensitiveHitAudit`、`RedisSetSensitiveWordProvider`/`SensitiveWordRefreshSubscriber`。
  - outbox/离线：`OutboxRecordService`/`OutboxStateMachine`/`OutboxBatchInserter`、`OfflineMessageService`（DB 主 + `RedisOfflineMessageService` 兜底）、`DeviceSyncStore`（per-device，默认关）、`MessageBrokerPublisher`（Rabbit/Kafka publishConfirmed）。
  - 上行：`ClientUpstreamMessageListener`（Rabbit/Kafka）、`UpstreamPartitionCoordinator`+`ConversationKeyResolver`（会话键分区亲和）。
  - 配置：`SystemRuntimeConfigReader`（读 `im_config` 开关：`im.message.max-length`/`image.enabled`/`voice.enabled`/`recall.enabled`/`recall.timeout-sec`/`sensitive-filter.enabled`）。
- **上下游依赖**：Dubbo（`im-database` 各 Mapper 服务、`ImBizIdDubboService`/Leaf 发号、`RiskRpcService`、好友/黑名单）、Redis（在线注册表 `im:user:{uid}`、序号、去重、禁用/群策略快照、离线兜底、outbox 投递标记）、MQ（RabbitMQ / Kafka 下行 + 上行）。
- **对外契约**：
  - HTTP：`POST /single`、`POST /group`、`POST /recall`、`POST /ack`、`POST /offline/replay`、`POST /single/list`、`POST /group/list`。
  - RPC：`MessageDubboService`、`NotificationDubboService`。
  - 返回码（真实 `ResultCode`）：`PARAM_ERROR(100400)`、`TOO_MANY_REQUESTS(100429)`、`MSG_CHAT_NOT_FOUND(401404)`、`MSG_CHAT_FORBIDDEN(401403)`、`MSG_CHAT_TYPE_MISMATCH(401422)`、`MSG_CHAT_MUTED(401423)`、`MSG_CHAT_OPERATION_FAILED(401500)`、`MSG_NOT_FOUND(402404)`、`MSG_UNSUPPORTED_OPERATION(402422)`、`MSG_RECALL_TIMEOUT(402423)`、`MSG_RECALL_NOT_BELONG(402424)`、`MSG_EDIT_AFTER_RECALL(402425)`、`MSG_EDIT_OPERATOR_MISMATCH(402426)`、`MSG_CONTENT_HAS_SENSITIVE(402427)`、`MSG_OPERATION_FAILED(402500)`、`MSG_GROUP_FORBIDDEN(403403)`、`MSG_GROUP_NOT_FOUND(403404)`、`MSG_GROUP_MUTED(403423)`、`MSG_GROUP_CONTENT_RESTRICTED(403424)`、`MSG_GROUP_OPERATION_FAILED(403500)`、`USER_DISABLED(801403)`、`RELATION_NOT_FRIEND(807426)`、`RELATION_IN_BLACKLIST(807427)`；缺身份 `AUTH_AUTHENTICATION_FAILED(201402)`。

## 2. 测试策略（本模块）

- **单元**（主力）：发送编排的闸门顺序与短路、幂等 raced-hit 回填、序号分配器（块式/rebalance/淘汰/并发）、会话视图合并、撤回/编辑权限与时窗、敏感词处置、outbox 状态机、路由计划。
- **契约**：`ResultCode`、`IMessageType` 双端码（`IMessageTypeContractTest`）、`MessageAckDto` 不暴露 userId、无 `@Transactional` 约束（`MessageServiceTransactionalIsolationTest`）。
- **集成**：真实 Redis 敏感词快照往返、离线 Redis 兜底、序号 baseline；MQ 往返冒烟（Rabbit）。
- **E2E**：登录→发送→拉取→ACK 全链路。
- **混沌**：离线库 DB down 时降级 Redis。
- **非功能**：热路径吞吐（既有 `MessageChainLoadTest`）、并发发送去重/序号、outbox 跨实例不重投、闸门 fail-open。
- **高风险区**：① 幂等（并发同 tempId 只落一条 + 回填权威 ID/seq）；② 序号单调不倒退（rebalance/淘汰）；③ outbox NO_ROUTE 转离线不乱序、跨实例恢复不重投；④ IDOR（历史越权）；⑤ 敏感词/闸门 fail-open 不误阻断主链路。

## 3. 功能用例（按子域分表）

### 3.1 单聊发送（sendSingleMessage）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-001 | P0 F | A、B 为好友，均正常 | `POST /single` 文本 | 落库一条，分配 messageId+sequence，回写双方会话视图，向 A/B 分发；返回 `SingleMessageSendVo` |
| MSG-002 | P0 N | 发送人被禁用（`im:user:disabled`） | 发送 | `UserStateGuard` 抛 `USER_DISABLED(801403)`；不落库不分发（`bannedSender_shortCircuits`） |
| MSG-003 | P0 N | A 与 B 非好友（含已删） | 发送 | `RelationshipGuard` 抛 `RELATION_NOT_FRIEND(807426)`；不落库不分发 |
| MSG-004 | P0 N | 任一方向拉黑 | 发送 | 抛 `RELATION_IN_BLACKLIST(807427)`「消息已发出，但被对方拒收」 |
| MSG-005 | P0 N | 单聊被禁言 | 发送 | `MuteService.isMutedInPrivate`→`MSG_CHAT_MUTED(401423)`；不落库 |
| MSG-006 | P1 N | fromId/toId 空 | 发送 | `PARAM_ERROR(100400)` |
| MSG-007 | P1 N | 图片消息但 `im.message.image.enabled=false` | 发送图片 | `MSG_UNSUPPORTED_OPERATION(402422)`「图片消息已关闭」 |
| MSG-008 | P1 N | 语音消息但 `voice.enabled=false` | 发送语音 | `MSG_UNSUPPORTED_OPERATION`「语音消息已关闭」 |
| MSG-009 | P1 B | 文本长度 > `im.message.max-length`（默认 500） | 发送超长文本 | `PARAM_ERROR`「单条消息最大长度为 N」 |
| MSG-010 | P2 F | 会话不存在 | 首发 | `resolveOrCreateSingleSession` 新建（userAId=min、userBId=max）；并发建会话 raced 回读 |

### 3.2 群聊发送（sendGroupMessage / sendGroupAction）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-020 | P0 F | 群有 N 个正常成员 | `POST /group` | 落库一条，分发给全体正常成员（`toList` 去重），群视图异步回写 |
| MSG-021 | P0 N | 群整体禁言/发送人被禁言 | 发送 | `MuteService.isMutedInGroup`→`MSG_GROUP_MUTED(403423)` |
| MSG-022 | P0 N | 群策略：`allowMute=0`（禁言至/禁止发言） | 发送 | `GroupMemberPolicyGuard`→`MSG_GROUP_MUTED` |
| MSG-023 | P1 N | 群策略：`allowImage=0` | 发图片（contentType 100/101） | `MSG_GROUP_CONTENT_RESTRICTED(403424)` |
| MSG-024 | P1 N | 群策略：`allowVoice=0` | 发语音（contentType 120） | `MSG_GROUP_CONTENT_RESTRICTED` |
| MSG-025 | P1 F | 群策略：`allowAtAll=0` 且消息含 @全体 | 发送 | 优雅降级：清 `mentionAll`（置 null），消息照常发出（不整条拒） |
| MSG-026 | P0 N | 群无有效成员 | 发送 | `MSG_GROUP_NOT_FOUND(403404)` |
| MSG-027 | P2 D | 群策略 Redis 读失败 | 发送 | 放行（可用性优先），不阻断主链路 |
| MSG-028 | P2 F | 群索引快照未加载（null） | 发送 | 不跳过、退化逐条查询，保证策略不漏判 |
| MSG-029 | P1 F | 群操作消息（sendGroupAction） | 入群/退群等 | 幂等（`findGroupMessage` 命中即忽略），按 `toList`∩成员分发 |

### 3.3 幂等（messageTempId / createXxxIgnoreDuplicateRequest）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-040 | P0 F | 首发 | 带 messageTempId 发送 | 原子去重占位成功，落库一条 |
| MSG-041 | P0 F | 同 (fromId, messageTempId) 重复请求 | 再发 | `createXxxIgnoreDuplicateRequest` 返回 false → `findXxxBySenderRequest` 命中 → 回填权威 messageId/sequence/time，返回已存在（`sendSingleMessageShouldReturnExistingWhenRequestIdRepeated`） |
| MSG-042 | P0 C | 并发两请求同 tempId | 同时打入 | 只落一条；败者回读命中同一 messageId（raced-hit）；无重复分发 |
| MSG-043 | P1 N | 并发插入失败但回读也为空（异常竞态） | — | 抛 `MSG_OPERATION_FAILED(402500)`（`concurrentInsertRaceNoReread`） |
| MSG-044 | P1 N | messageTempId 缺失 | 发送 | `ensureClientRequestId`→`PARAM_ERROR`「客户端请求ID不能为空」 |
| MSG-045 | P1 B | messageTempId 长度 > 64 | 发送 | `PARAM_ERROR`「客户端请求ID不能超过64字符」 |
| MSG-046 | P1 F | 关档模式（archive off） | 重复发 | `SendDedupStore` SETNX + TTL 占位；快照 encode/decode 回填（`SendDedupStoreTest`） |
| MSG-047 | P2 X | archive on（archive off 两模式） | 重复发 | archive on=INSERT ON CONFLICT；archive off=Redis SETNX；两模式幂等语义一致 |

### 3.4 序号与时序（SessionSequenceAllocator / SessionSequenceRedis）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-060 | P0 F | 冷启动 | 连续发号 | 从 baseline 起单调连续（`monotonicContiguousFromColdStart`/`coldStartHonorsPersistedBaseline`） |
| MSG-061 | P0 B | block-size=1 | 发号 | 等价逐条 INCR（零风险默认，`blockSizeOneEqualsPerMessageIncr`） |
| MSG-062 | P1 P | block-size>1 | 批量发号 | 摊薄 Redis 往返为 1/blockSize（`amortizesRedisRoundTrips`） |
| MSG-063 | P0 C | 两实例短暂同时认为拥有会话 | 各自预留块 | 块严格不相交、绝不重号（`twoInstancesNeverReuseSequence_rebalanceSafety`） |
| MSG-064 | P0 F | 归属被收走后收回 | 未 evictAll | 必须 `evictAll` 兑现块尾作废，否则序号倒退（`regainedOwnershipMustNotEmitLowerSequence`） |
| MSG-065 | P1 B | 会话数超 maxSessions | LRU 淘汰 | 淘汰最久未用、块尾作废；仍单调（`evictionKeepsMonotonicPerSession`） |
| MSG-066 | P0 C | 单会话高并发 next | 并发发号 | 唯一且完整、无重号（`concurrentNextIsUniqueAndComplete`） |
| MSG-067 | P1 N | 预留返回非法值 | 发号 | 抛 `IllegalStateException`→`MSG_OPERATION_FAILED`「生成消息序列失败」 |
| MSG-068 | P2 B | baseline 为 null | 冷启动 | 用 need-baseline sentinel（`SessionSequenceRedisTest`） |

### 3.5 会话视图合并（ChatViewCoalescer / updateChatView）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-080 | P1 F | 接收方短窗口多条 | 连续入队 | 合并成一次 delta（未读累加，`receiverEventsShouldMergeIntoOneDelta`） |
| MSG-081 | P0 F | 发送方后接收方事件混合 | 入队 | 先 reset（发送方清零）再自增，未读不被污染（`senderThenReceiverMustResetBeforeIncrementing`） |
| MSG-082 | P1 F | 接收方后发送方 | 入队 | 丢弃更早的未读 delta（`receiverThenSenderShouldDiscardEarlierUnreadDelta`） |
| MSG-083 | P1 C | 并发写同 (session,owner) | — | `incrementChatViewIfExists` DB 侧原子自增，规避并发丢增/序号空洞虚高 |
| MSG-084 | P2 F | 会话视图首次出现 | 发送 | 补齐初值新建；并发他人已建则回退原子自增 |

### 3.6 敏感词过滤（maskSensitiveContent）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-090 | P0 N | 文本含「拦截」词 | 发送 | `BlockSensitiveWordFilter` 命中→记命中+审计→抛 `MSG_CONTENT_HAS_SENSITIVE(402427)`；不落库不分发 |
| MSG-091 | P0 F | 文本含「替换」词（非拦截） | 发送 | `SensitiveWordFilter` 掩码脱敏后继续落库/分发（`maskSensitiveWord_masksBodyAndStillDispatches`） |
| MSG-092 | P1 D | 敏感词过滤器抛异常 | 发送 | fail-open 放行原文（拦截判定异常→放行；脱敏异常→原文），不阻断主流程 |
| MSG-093 | P2 D | `im.message.sensitive-filter.enabled=false` | 发送 | 跳过过滤 |
| MSG-094 | P2 F | 命中统计/审计失败 | 发送 | 统计/审计尽力而为，绝不改变拦截/替换结果与主流程 |
| MSG-095 | P1 F | 图片/文件消息 | 发送 | 仅文本正文参与过滤，非文本不涉及 |
| MSG-096 | P2 F | Redis 敏感词快照结构化往返 | 发布/失效 | `RedisSensitiveWordIntegrationTest` 真实 Redis 往返 |

### 3.7 撤回 / 编辑 / 正在输入（recallMessage / handleMessageAction）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-110 | P0 F | 本人 120s 内的消息 | `POST /recall`（453） | 状态更新为 RECALL_MESSAGE + 保存原文到 ext，向目标分发撤回 |
| MSG-111 | P1 N | `im.message.recall.enabled=false` | 撤回 | `MSG_UNSUPPORTED_OPERATION`「消息撤回已关闭」 |
| MSG-112 | P0 F | 已撤回消息 | 再撤回 | 幂等：识别 RECALL 态即忽略（不报错） |
| MSG-113 | P0 S | 撤回他人单聊消息 | 撤回 | 抛「仅支持撤回本人发送的消息」 |
| MSG-114 | P1 F | 群管理员/群主撤回成员消息 | 撤回 | 放行；非管理员撤他人→`MSG_GROUP_FORBIDDEN(403403)` |
| MSG-115 | P0 B | 消息超时窗口（默认 120s，群按 `recallTimeoutSec`） | 撤回 | `MSG_RECALL_TIMEOUT(402423)` |
| MSG-116 | P1 N | 目标消息不属于当前会话 | 撤回 | `MSG_RECALL_NOT_BELONG(402424)` |
| MSG-117 | P1 N | 目标消息不存在 | 撤回 | `MSG_NOT_FOUND(402404)` |
| MSG-118 | P1 N | 编辑已撤回消息 | 编辑（451） | `MSG_EDIT_AFTER_RECALL(402425)` |
| MSG-119 | P1 N | 编辑者≠操作者 | 编辑 | `MSG_EDIT_OPERATOR_MISMATCH(402426)` |
| MSG-120 | P1 S | 编辑他人消息 | 编辑 | 抛「仅支持编辑本人发送的消息」 |
| MSG-121 | P2 F | 正在输入（457） | handleMessageAction | 仅在线直推对端，不落库/不补发/异常吞掉；空 toId 跳过；群 typing 不转发 |
| MSG-122 | P2 N | recall messageType≠MESSAGE_OPERATION | 撤回 | `PARAM_ERROR` |

### 3.8 历史增量拉取（singleList / groupList）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-140 | P0 F | 会话参与者 | `POST /single/list` minSequence | 返回 ≤limit 条 + `nextSequence` + `maxSequence` + `hasMore`（limit+1 探测，`singleListShouldReturnCursorMetadataWithLimitPlusOne`） |
| MSG-141 | P1 B | 空页 | 拉取 | 游标保持 fromSequence 不变（`singleListShouldKeepCursorWhenPageIsEmpty`） |
| MSG-142 | P0 S | 非会话参与者 | 拉取单聊 | `MSG_CHAT_FORBIDDEN(401403)`（IDOR 防护，`nonParticipant_throwsChatForbidden`） |
| MSG-143 | P0 S | 非群成员/已退群 | 拉取群聊 | `MSG_CHAT_FORBIDDEN`（校验 `ImGroupMemberPo` 状态） |
| MSG-144 | P1 N | 会话不存在 | 拉取 | `MSG_CHAT_NOT_FOUND(401404)` |
| MSG-145 | P1 N | 会话类型不匹配（用群接口拉单聊会话） | 拉取 | `MSG_CHAT_TYPE_MISMATCH(401422)` |
| MSG-146 | P2 B | limit 超 200 / 为空 | 拉取 | normalizeLimit 收敛到 [1,200]，缺省 200 |
| MSG-147 | P1 N | sessionId/userId 空 | 拉取 | `PARAM_ERROR` |

### 3.9 ACK / 离线补投（Controller + Orchestrator）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-160 | P0 S | 网关注入 X-User-Id | `POST /ack` | 确认人取自网关头，**不接受**请求体传入（`ackShouldUseGatewayInjectedUserIdNotRequestBody`；`MessageAckDto` 无 userId 字段） |
| MSG-161 | P0 N | 缺 X-User-Id 头 | ack/replay | `AUTH_AUTHENTICATION_FAILED(201402)`「缺少可信用户身份」（防绕过网关操作他人离线队列） |
| MSG-162 | P0 F | 有离线消息 | ack | `acknowledgeDelivered` 从离线队列移除 + outbox `markDeliveredByMessageId`（幂等，best-effort，异常不影响清理） |
| MSG-163 | P1 F | 带 deviceType | ack/replay | 额外触发 per-device 槽自清/补投（默认关时无副作用） |
| MSG-164 | P0 F | 重连补发 | `POST /offline/replay` | 分页 pull（200×≤20 批），覆盖用户全部在线端 broker；已入 outbox 后释放 DB claim |
| MSG-165 | P1 B | Redis 兜底满批 | replay | 单次 pull 后即停翻页（避免重复写 4000 outbox，`replayRedisFallbackFullBatchShouldStopAfterOnePull`） |
| MSG-166 | P0 S | 请求体 fromId≠网关身份 | `POST /single` | `assertTrustedSender` 抛 `AUTH_AUTHENTICATION_FAILED`（防伪造发送人）；本地直连无头时兼容不拦 |

### 3.10 下行分发 & outbox 可靠性（DefaultMessageLifecycleOrchestrator / OutboxStateMachine）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-180 | P0 F | 目标多端在线于不同 broker | dispatch | 按用户全部在线 broker 分组扇出，各节点只投本地 channel、不重复（`dispatchShouldFanOutToAllBrokersOfMultiDeviceUser`） |
| MSG-181 | P0 F | 目标完全离线 | dispatch | 走离线库（`storeOfflineBatch`）+ 触发系统推送唤起 App（`dispatchShouldStoreOfflineMessageWhenUserNotOnline`） |
| MSG-182 | P0 F | broker confirm ACK | onConfirm | outbox `markSent`；打点成功 |
| MSG-183 | P0 F | broker confirm 超时 | onConfirm | 按失败 `scheduleRetry`（`confirmTimeoutSchedulesRetry`） |
| MSG-184 | P0 F | NO_ROUTE（离线/未连节点） | onConfirm unroutable | `markDlx` + 转离线，**不 broker 重试**（避免重复投递与时序错乱，`unroutableMessageGoesOfflineAndNeverRetriesOrMarksSent`） |
| MSG-185 | P1 F | broker NACK | onConfirm | `scheduleRetry`（`nackSchedulesRetry`） |
| MSG-186 | P0 B | 重试达 maxRetry(3) | scheduleRetry | `markDlx` + 降级离线存储 + 触发推送 |
| MSG-187 | P0 B | 重复/乱序 BROKER_ACK 对同 outboxId | transit | 状态不回退（已 SENT/DELIVERED/DLX 吸收为无操作，`duplicateAndOutOfOrderConfirmMustNotRegressState`） |
| MSG-188 | P0 F | 正常生命周期 | CREATE→ACK→CLIENT_ACK | PENDING→SENT→DELIVERED；重试耗尽→DLX（`normalLifecycleMustReachDelivered...`） |
| MSG-189 | P0 C | 多实例周期恢复 | recoverPendingOutbox | `claimForRecovery` 原子领取 + 续租，跨实例只一个领到，杜绝重复投递（`recoverPendingOutboxShouldRequeueDurableRecords`） |
| MSG-190 | P1 B | 分发队列满 | offerDispatch 失败 | 转 scheduleRetry（`dispatch queue full`），不丢消息 |
| MSG-191 | P2 F | outbox 批量插入 | OutboxBatchInserter | 批量提交，失败直连重试；重复直连重试确认已提交；关闭回退单条（`OutboxBatchInserterTest`） |
| MSG-192 | P1 D | 离线库 DB down | store | 降级 Redis 兜底（`OfflineDbDownChaosTest`） |

### 3.11 上行确认 & 通知（ClientUpstreamMessageListener / NotificationDubboServiceImpl）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-200 | P0 F | 上行消息处理失败 | listener | 带 requestId 回执 SEND_FAILED 通知发送方（`ackFailureShouldNotifySenderWithRequestId`） |
| MSG-201 | P1 N | 无发送方信息的上行 | listener | 忽略（`ackWithoutSenderShouldBeIgnored`） |
| MSG-202 | P1 F | 在线通知 | deliverNotification | 逐 broker 直推；离线且 persist → 落离线库补投；离线不 persist → 丢弃（尽力而为） |
| MSG-203 | P2 F | 分区亲和开启但上行未分区 | 启动校验 | 告警（限频，`shouldWarnWhenAffinityEnabledButUpstreamNotPartitioned`） |

### 3.12 无本地事务约束（MessageServiceTransactionalIsolationTest）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-210 | P0 C | — | 静态扫描 `MessageServiceImpl` | 无任何 `@Transactional`（走 Dubbo 不连库，否则 NoSuchBean TransactionManager，`messageServiceShouldNotUseTransactional`） |
| MSG-211 | P1 C | — | 扫描 Application | 未启用 `@EnableTransactionManagement`（`applicationShouldNotEnableTransactionManagement`） |

### 3.13 风控闸门接入（MessageRiskGuard，详见 risk-domain/03）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MSG-220 | P0 F | 风控决策=拦截档（CHALLENGE/REVIEW/THROTTLE/REJECT/BAN） | 发送 | `MessageRiskGuard.check` 抛 `TOO_MANY_REQUESTS(100429)`。引用 RISK-GRD-013 |
| MSG-221 | P0 D | 风控 RPC 抛异常 | check | 5s 熔断窗口打开、放行（不放大主链路故障）。引用 RISK-GRD-001 |
| MSG-222 | P1 F | 文本含 URL / 相同内容 | 抽特征 | `MessageRiskFeatures`：hasUrl、contentHash（NFKC 归一 + SHA-256 12 字节指纹）、conversationType/recipientCount。引用 RISK-GRD-030~033 |
| MSG-223 | P2 B | eventId（`message:{from}:{tempId}`）拼出 >64 | check | `normalizeEventId` 归一为 UUID，不越界 |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 验收 |
|---|---|---|---|
| MSG-240 | P1 P | 热路径吞吐 | 单会话/聚合发送吞吐达基线（`MessageChainLoadTest`）；序号块分配、关系放行缓存、payload 单次序列化、视图合并生效 |
| MSG-241 | P0 C | 幂等 + 序号并发安全 | 并发同 tempId 只落一条；单会话并发 next 唯一完整单调 |
| MSG-242 | P0 C | outbox 跨实例不重投 | `claimForRecovery` 原子领取；NO_ROUTE 不重试转离线，重连有序拉取不丢不乱序 |
| MSG-243 | P0 S | 越权防护 | 历史拉取 IDOR（会话参与者/群成员校验）；ACK/replay 身份取自网关不可伪造 |
| MSG-244 | P1 D | 闸门 fail-open | 风控/黑名单/群策略/禁用集 Redis/RPC 抖动时放行，不阻断消息主链路 |
| MSG-245 | P2 X | MQ 双栈兼容 | Rabbit/Kafka 两 publisher 语义一致（confirm/return ↔ send future 收敛为统一结果） |

## 5. 现有自动化基线 + 缺口

**已存在**（`im-message/im-message-service/src/test/java/com/xy/lucky/message`）：

| 测试类 | 覆盖 | 对应用例 |
|---|---|---|
| `service/impl/MessageServiceImplTest`（23） | 单/群 happy path、禁用/非好友/禁言/敏感词拦截/脱敏短路、幂等 raced-hit、并发无回读、群空成员、历史游标与 IDOR 三态 | MSG-001~005,020~021,026,040~043,090~091,140~145 |
| `service/impl/MessageServiceTransactionalIsolationTest`（2） | 无 `@Transactional` / 未启用事务管理 | MSG-210~211 |
| `message/DefaultMessageLifecycleOrchestratorTest`（26） | 在线/离线分发、多端扇出、在线设备列表、强制登出、replay、ack、confirm 超时/nack/ack/unroutable/outbox 恢复 | MSG-160~189 |
| `message/ChatViewCoalescerTest`（3） | 未读合并、发送方 reset、接收方丢弃更早 delta | MSG-080~082 |
| `sequence/SessionSequenceAllocatorTest`（11） | 冷启动单调、摊薄、block=1、baseline、独立会话、rebalance 安全、收回不倒退、evictAll 幂等、淘汰单调、并发唯一完整、预留失败 | MSG-060~067 |
| `redis/SessionSequenceRedisTest`（2） | baseline sentinel / 冷启动 baseline | MSG-068 |
| `repository/SendDedupStoreTest`（5） | 快照 encode/decode、SETNX+TTL、重复 false、find | MSG-046 |
| `message/outbox/OutboxStateMachineTest`（2） | 幂等/乱序不回退、正常达 DELIVERED、耗尽达 DLX | MSG-187~188 |
| `message/outbox/OutboxBatchInserterTest`（4） | 批量、失败直连重试、重复确认、关闭回退单条 | MSG-191 |
| `controller/MessageControllerTest`（7+） | 网关身份匹配/拒伪造、replay/ack 用网关身份、缺头拒绝、DTO 不暴露 userId、per-device | MSG-160~161,163,166 |
| `rpc/MessageDubboServiceImplTest`（4） | RPC 委派 | RPC 契约 |
| `listener/ClientUpstreamMessageListenerTest`（5） | ack 失败回执 requestId、无 sender 忽略、分区亲和告警限频 | MSG-200~201,203 |
| `sensitive/*`（多） | 敏感词快照往返/结构化规则/命中记录/刷新订阅/过滤配置 | MSG-096 |
| `e2e/FullLinkE2ETest`、`RabbitMqRoundTripE2ESmokeTest`、`OfflineMessageRedisE2ESmokeTest` | 全链路 / MQ 往返 / 离线 Redis 冒烟 | MSG-164,181,245 |
| `chaos/OfflineDbDownChaosTest`（1） | DB down 降级 Redis | MSG-192 |
| `shard/*`、`message/offline/*`、`loadtest/MessageChainLoadTest` | 分区/会话键、设备同步存储、压测 | MSG-240,180 |

**P0/P1 缺口（建议补测）**：

- **P0** 群成员策略 `GroupMemberPolicyGuard`（MSG-022~028，尤其 @全体优雅降级、fail-open、索引未加载不跳过）无专项单测。
- **P0** `RelationshipGuard` 放行缓存 TTL/黑名单 fail-open（MSG-003/004/244）无独立单测。
- **P0** `MessageRiskGuard` 熔断/放行 + `MessageRiskFeatures` 抽取（MSG-220~223）无单测（风控册建议 RISK-GRD-001 为 P0）。
- **P1** 撤回/编辑全路径（MSG-110~122：时窗、群管理员权限、编辑不一致、typing）除隐含在 Service 测外无专门覆盖。
- **P1** 消息特征开关（image/voice/max-length，MSG-007~009）与 `UserStateGuard` 快照/回退（MSG-002 已覆盖禁用短路，快照刷新未测）。
- **P1** `NotificationDubboServiceImpl.deliverNotification` 在线/离线/persist 分支（MSG-202）。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 单聊发送 + 闸门 | MSG-001~010 | `MessageServiceImplTest` ✓（策略/关系闸缓存缺） |
| 群聊发送 + 群策略 | MSG-020~029 | `MessageServiceImplTest` 部分；`GroupMemberPolicyGuard` 缺 |
| 幂等去重 | MSG-040~047 | `MessageServiceImplTest`/`SendDedupStoreTest` ✓ |
| 序号/时序 | MSG-060~068 | `SessionSequenceAllocatorTest`/`SessionSequenceRedisTest` ✓ |
| 会话视图合并 | MSG-080~084 | `ChatViewCoalescerTest` ✓ |
| 敏感词 | MSG-090~096 | `sensitive/*` ✓；Service 层拦截/脱敏 ✓ |
| 撤回/编辑/typing | MSG-110~122 | 缺专项 |
| 历史拉取 IDOR | MSG-140~147 | `MessageServiceImplTest` ✓ |
| ACK/离线补投 | MSG-160~166 | `MessageControllerTest`/`Orchestrator` ✓ |
| 下行/outbox 可靠性 | MSG-180~192 | `DefaultMessageLifecycleOrchestratorTest`/`OutboxStateMachineTest`/`OutboxBatchInserterTest`/`OfflineDbDownChaosTest` ✓ |
| 上行确认/通知 | MSG-200~203 | `ClientUpstreamMessageListenerTest` 部分 |
| 无本地事务 | MSG-210~211 | `MessageServiceTransactionalIsolationTest` ✓ |
| 风控闸门 | MSG-220~223 | 引用 risk-domain/03（`MessageRiskGuard` 单测缺） |
| 非功能 | MSG-240~245 | `MessageChainLoadTest`/E2E ✓，余部分 |
