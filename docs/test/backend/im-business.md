# im-business 测试方案（短码 BIZ）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md) 六节结构。用例编号 `BIZ-<3位>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 幂等 I / 性能 P。
> 风控接入（`BusinessRiskGuard` / 举报-申诉编排的闸门语义）只在本册引用，深度见 [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md)，不重复。

## 1. 模块概览

- **职责**：社交业务编排层——好友关系链、群组全生命周期、会话/设备/表情、业务实时通知编排、客户端举报/申诉入口。**不直连业务库**，经 Dubbo（`im-database` / `im-message` / `im-risk`）读写；自身走 WebFlux（控制器返回 `Mono<>`，重活 offload 到 `@Qualifier("virtualThreadExecutor")`）。
- **关键组件**（`im-business-service/src/main/java/com/xy/lucky/business/`）：
  - 控制器：`RelationshipController`（`/api/{version}/relationship`）、`GroupController`（`/api/{version}/group`）、`RiskReportController`（`/api/{version}/risk`）、`ChatController`、`DeviceController`、`StickerController`、`UserController`。
  - 服务：`RelationshipServiceImpl`、`GroupServiceImpl`（含成员上限/角色/邀请审批/禁言）、`ChatServiceImpl`、`RiskReportService`（薄封装 Dubbo `RiskReportRpcService`）、`MuteService` + `MuteExpireListener`、`GroupViewAssembler`。
  - 通知：`notification/NotificationCenter`、`NotificationEvent`、`NotificationEventType`（点分事件名的单一事实源）。
  - 风控/配置：`risk/BusinessRiskGuard`、`config/SystemRuntimeConfigReader`（读 Redis Hash `im:config:all`，5s 本地缓存，fail-open）。
  - 身份：`web/CurrentUserIdArgumentResolver`（`@CurrentUserId Long`，来自可信网关头，body 里客户端自带 userId 一律被覆盖）。
- **上下游依赖**：Dubbo（`NotificationDubboService`→im-message、`RiskRpcService`/`RiskReportRpcService`→im-risk、im-database 关系/群/会话仓储）；Redis（禁言状态、`im:config:all` 快照、分布式锁 `lock:relationship:*` / `invite:{groupId}`）；MQ 经 im-message 扇出。
- **对外契约**：HTTP 端点见第 3 节；返回码用 webflux 版 `ResultCode`（`com.xy.lucky.general.response.domain`，8 位 `1 MM BB SSS`）。核心码：好友 `807xxx`、群 `802xxx`、会话 `803xxx`、表情 `806xxx`、用户 `801xxx`、通用 `TOO_MANY_REQUESTS(100429)` / `FORBIDDEN(403)` / `PARAM_ERROR(100400)`。业务异常基类 `GlobalException`（3 构造：`(msg)` 默认码 / `(ResultCode)` / `(ResultCode,msg)`）；`ChatException`/`GroupException`/`MessageException`（好友域用，默认 `RELATION_OPERATION_FAILED`）/`StickerException`。

## 2. 测试策略（本模块）

- **单元（主力）**：`RelationshipServiceImpl` / `GroupServiceImpl` / `ChatServiceImpl` 的判定分支（状态机式的申请/审批、群角色权限矩阵、成员上限、幂等）——Mockito 打桩仓储与 Dubbo 引用。已有基线覆盖度高（见第 5 节）。
- **契约**：`ResultCode` 码与 i18n key；`NotificationEventType` 的点分名与客户端刷新前缀约定（`friend.* / group.* / conversation.*`）逐字对齐；`@CurrentUserId` 解析 fail-closed。
- **集成/E2E**：通知经 Dubbo 到 im-message 的扇出；举报→审核→处置→申诉全闭环（见 risk-domain E2E）。
- **高风险区**：① 权限/越权（群主/管理员权限矩阵、审批 IDOR）；② 幂等（好友申请重复、拉黑重复、审批重复受理）；③ 并发（同群并发邀请/踢人、双向好友创建）；④ 开关强拦截（举报/申诉 `FORBIDDEN`，不可绕 UI）。

## 3. 功能用例（按子域分表）

### 3.1 好友申请 / 关系链（`RelationshipServiceImpl`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| BIZ-001 | P0 F | A、B 非好友 | `POST /relationship/requestContact` fromId=A toId=B | 创建申请（typed `nextFriendApplyId`/`nextFriendshipRequestId`），`expireTime=now(UTC)+7d`，返回 `FriendApplyVo`；向 B emit `FRIEND_REQUEST_CREATED` |
| BIZ-002 | P0 N | — | A 申请加自己（toId=A） | 自加守卫先于风控/锁：抛 `RELATION_ADD_SELF(807422)` |
| BIZ-003 | P1 N | A、B 已是好友 | A 再申请加 B | `RELATION_ALREADY_FRIEND(807409)` |
| BIZ-004 | P1 I | A→B 存在 pending | A 再次申请 B | `RELATION_REQUEST_SENT(807423)`（不重复建单，幂等） |
| BIZ-005 | P1 F | B→A 存在 pending | A 申请加 B | `RELATION_REQUEST_MUTUAL(807425)`（提示去"新的好友"处理） |
| BIZ-006 | P1 N | — | 申请 toId=不存在用户 | `USER_NOT_FOUND(801404)` |
| BIZ-007 | P2 B | — | message 长度 501 | 参数校验失败（`message ≤500`）→ `PARAM_ERROR/400` |
| BIZ-008 | P0 F | B 收到 A 的申请 requestId=R | B `POST /relationship/approveContact` id=R approveStatus=1 | 建立双向好友（`createBidirectionalFriendship` 幂等），emit `FRIEND_REQUEST_HANDLED` + 双向 `FRIEND_RELATION_CREATED` |
| BIZ-009 | P0 S | 申请 R 的 target 是 B | C（非 target）approve R | IDOR 守卫：`approverId != targetId` → `RELATION_FRIEND_NOT_FOUND(807404)`（不泄露存在性） |
| BIZ-010 | P1 I | R 已处理（applyStatus≠0） | 再 approve R | `RELATION_REQUEST_HANDLED(807424)` |
| BIZ-011 | P1 N | R 已过期 | approve R | `RELATION_REQUEST_EXPIRED(807410)` |
| BIZ-012 | P1 N | approveStatus 传空 | approve | `RELATION_APPROVAL_INVALID(807400)` |
| BIZ-013 | P1 F | A、B 好友 | `POST /relationship/deleteFriendById` | 双向删除，emit 双向 `FRIEND_RELATION_REMOVED` |
| BIZ-014 | P1 F | A、B 好友 | `POST /relationship/blockFriend` | 单向黑名单 `ImFriendBlacklistPo(source=MANUAL, blackUntil=null 永久)`，emit `FRIEND_BLACKLIST_CHANGED`（仅本人多端） |
| BIZ-015 | P0 I | A 已拉黑 B | A 再次 blockFriend B | 幂等返回 true，不重复插入 |
| BIZ-016 | P2 N | — | A 拉黑自己 | `RELATION_OPERATION_FAILED`（"不能拉黑自己"） |
| BIZ-017 | P1 F | A 已拉黑 B | `POST /relationship/unblockFriend` | 删除黑名单行，emit `FRIEND_BLACKLIST_CHANGED` |
| BIZ-018 | P1 F | A、B 好友 | `POST /relationship/updateFriendRemark` remark="x" | 落库；remark 置空串→归一为 null（清除）；emit `FRIEND_REMARK_UPDATED`（仅本人多端） |
| BIZ-019 | P1 N | A、B 非好友 | updateFriendRemark | `RELATION_NOT_FRIEND(807426)` |
| BIZ-020 | P2 F | A 拉黑了 C | `GET /relationship/contacts/list` | 联系人列表过滤掉被拉黑者；remark 取自 relation 行 |
| BIZ-021 | P2 B | — | `POST /search/getFriendInfoList` keyword 空/空白 | 返回空列表（不报错） |
| BIZ-022 | P2 C | A→B、B→A 同时到达 | 并发双向申请 | 命中互相 pending 分支之一，最终一致不产生两条独立好友请求死锁 |

### 3.2 群创建 / 邀请 / 成员 / 群策略（`GroupServiceImpl`）

成员上限：`im.group.max-members`（默认 500，`maxGroupMembers()=max(1, 配置值)`）；角色码 `MEMBER=0 / OWNER=1 / ADMIN=2`；joinMode ∈ `FREE / APPROVE / BAN`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| BIZ-030 | P0 F | A 有好友 B、C | `POST /group/create` memberIds=[B,C] | 建群，owner=A（`GROUP_OWNER`），去重去自身；emit `GROUP_CREATED`；返回 `GroupTextResultVo`；9 宫格头像异步生成 |
| BIZ-031 | P1 N | — | create memberIds 为空 | `PARAM_ERROR`（"至少需要一个被邀请人"） |
| BIZ-032 | P0 B | 上限=500 | create 使 inviteeCount+1 = 501 | `ensureCreateGroupCapacity` 超限 → `GROUP_OPERATION_FAILED`（"群成员人数不能超过 N"）；=500 通过 |
| BIZ-033 | P1 D | 建群持久化中途失败 | 触发 RuntimeException | 补偿删除已建群/成员，不留脏数据 |
| BIZ-034 | P0 F | 群 joinMode=FREE，A 在群 | `POST /group/invite` memberIds=[X] | `directAddInvitees` 立即加入，emit `GROUP_MEMBERS_ADDED`（`group.member.added`） |
| BIZ-035 | P0 F | 群 joinMode=APPROVE | invite [X] | 建 `ImGroupInviteRequestPo`（expire+7d）+ 向 X 发 **401 `INVITE_TO_GROUP`** 单聊消息驱动审批气泡；不立即入群 |
| BIZ-036 | P1 N | 群 joinMode=BAN，邀请者非管理员 | invite | `GROUP_PERMISSION_DENIED(802403)`（"群已关闭普通成员邀请"）；管理员则直加 |
| BIZ-037 | P1 N | 邀请者不在群 | invite | `GROUP_MEMBER_NOT_IN(802426)` |
| BIZ-038 | P1 B | 邀请使群超上限 | invite | `ensureGroupCapacity` → `GROUP_MEMBER_LIMIT_EXCEEDED(802424)` |
| BIZ-039 | P0 F | X 收到邀请 requestId=R | `POST /group/approve` requestId=R | `handleInviteRequestApproval`：入群，emit `GROUP_INVITE_HANDLED` |
| BIZ-040 | P1 N | R 不存在 | approve | `GROUP_APPLY_NOT_FOUND(802435)` |
| BIZ-041 | P1 N | R 已过期 | approve | `GROUP_INVITE_EXPIRED(802434)` |
| BIZ-042 | P1 I | R 已处理 | approve | 返回"群申请已处理"，不重复入群 |
| BIZ-043 | P1 S | R 的 invitee 是 X | 非 X 且非管理员 approve R | `validateInviteApprovalPermission` 拒绝 |
| BIZ-044 | P0 F | 管理员 A，目标 T 在群 | `POST /group/member/kick` | 移除 T，发 1005 `KICK_FROM_GROUP`，解禁言，`notifyGroupMemberRemoved` 定向通知 T |
| BIZ-045 | P1 N | A 非管理员 | kick | `GROUP_PERMISSION_DENIED(802403)` |
| BIZ-046 | P1 N | 管理员踢群主/其他管理员 | kick | `GROUP_CANNOT_REMOVE_ADMIN(802429)` |
| BIZ-047 | P2 N | — | kick 自己 | `GROUP_REMOVE_SELF(802430)` |
| BIZ-048 | P0 F | A 在群非群主 | `POST /group/quit` | 退群，发 1005 `LEAVE_GROUP`，emit 定向 `GROUP_MEMBER_REMOVED` |
| BIZ-049 | P1 N | A 是群主 | quit | `GROUP_OWNER_CANNOT_QUIT(802427)` |
| BIZ-050 | P0 F | 群主 A，T 在群 | `POST /group/transferOwner` targetUserId=T | 群主转移；持久化失败回滚成员角色（`GROUP_OPERATION_FAILED`） |
| BIZ-051 | P1 N | 非群主发起 | transferOwner | `GROUP_TRANSFER_ONLY_OWNER(802436)` |
| BIZ-052 | P2 N | — | transferOwner 给自己 | `GROUP_OWNER_TRANSFER_SELF(802423)` |
| BIZ-053 | P1 N | 新群主不在群 | transferOwner | `GROUP_MEMBER_NOT_IN(802426)` |
| BIZ-054 | P1 F | 群主 A | `POST /group/member/setAdmin` role=ADMIN | 设管理员成功 |
| BIZ-055 | P1 N | 非群主 | setAdmin | `GROUP_ADMIN_ONLY_OWNER(802428)` |
| BIZ-056 | P1 N | setAdmin 目标是群主 | setAdmin | `GROUP_OWNER_ROLE_IMMUTABLE(802438)` |
| BIZ-057 | P1 F | 管理员 A | `POST /group/setJoinMode` code∈{FREE,APPROVE,BAN} | 设置成功；非法 code → `GROUP_JOIN_WAY_INVALID(802431)` |
| BIZ-058 | P1 F | 管理员 A，T 普通成员 | `POST /group/member/mute` mute=true duration=D | 写 Redis 禁言（`MuteService`），到期由 `MuteExpireListener` 解除 |
| BIZ-059 | P1 N | mute 目标是群主/管理员 | muteMember | `GROUP_CANNOT_MUTE_ADMIN(802433)` |
| BIZ-060 | P1 F | 管理员 A | `POST /group/muteAll` | 全员禁言开关（`MuteService.muteAllInGroup/unmuteAllInGroup`）；非管理员被 `validateAdminPermission` 拒 |
| BIZ-061 | P0 F | 群主 A | `POST /group/dismiss` | 发 1005 `REMOVE_GROUP` + emit `GROUP_DISMISSED` 后删除；非群主 → `GROUP_DISBAND_ONLY_OWNER(802437)` |
| BIZ-062 | P1 F | 请求者 R 在群 | `POST /group/member` | 返回成员映射，回填 R 自己的好友备注，禁言态取 **Redis**（非 DB 标志） |
| BIZ-063 | P2 C | 两管理员并发踢同一 T | 并发 kick | 锁 `invite:{groupId}` 内串行，第二次命中 `GROUP_MEMBER_NOT_IN`，不双发通知 |

### 3.3 通知编排（`NotificationCenter` / `NotificationEventType`）

`NotificationCenter` 经 Dubbo `NotificationDubboService`（category=`BUSINESS`，`persist=false`）发到 im-message；发射失败仅 warn，不阻断主流程。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| BIZ-070 | P1 F | — | 好友申请成功 | `notify(targetId, of(FRIEND_REQUEST_CREATED))` → 客户端按前缀 `friend.request.*` 刷新新的好友列表 |
| BIZ-071 | P1 F | — | 建群成功 | `notifyGroupMembers(gid, GROUP_CREATED, actor, ...)` 全员扇出 |
| BIZ-072 | P0 F | — | 私有字段变更（好友备注/群备注/会话设置） | 仅 emit 给操作者本人多端（`FRIEND_REMARK_UPDATED`/`GROUP_REMARK_UPDATED`/`CONVERSATION_SETTING_UPDATED`），绝不群扇出 |
| BIZ-073 | P1 F | — | 改群内昵称（公开） | emit `GROUP_MEMBER_UPDATED`（`group.member.updated`）全群广播，但不落 1005（不冒未读红点/不顶会话摘要） |
| BIZ-074 | P1 D | Dubbo notify 抛异常 | 触发通知 | `dispatch` try/catch 只 warn，业务操作已提交、结果不回滚 |
| BIZ-075 | P2 B | — | 群状态突变（禁言/角色/公告/踢人对剩余成员） | 走 1005 `GROUP_OPERATION` 就地下发，业务通知轨**不再发射**（`[1005 轨]` 类型仅为共享词汇） |
| BIZ-076 | P2 X | — | 校验 `NotificationEventType.type()` 点分名 | 与客户端约定逐字一致（`friend.blacklist.changed` 等） |

### 3.4 举报 / 申诉编排（`RiskReportController` + `RiskReportService`）

> 闸门与端到端处置深度见 [`risk-domain/03`](../risk-domain/03-guards-integration.md) 与 [`risk-domain/01`](../risk-domain/01-im-risk-engine.md)。此处覆盖 im-business 网关层的开关强拦截与入参契约。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| BIZ-080 | P0 F | `im.risk.report.enabled=true`（默认） | `POST /risk/reports` {requestId,targetType,targetId,reason,description} | 经 `BusinessRiskGuard.check(REPORT_SUBMIT,...)` 后 `reportRpcService.submit(RiskReportCommand)`，返回 `RiskReportReceipt` |
| BIZ-081 | P0 S | `im.risk.report.enabled=false` 已发布 | 绕过 UI 直接 `POST /risk/reports` | `SystemRuntimeConfigReader.getBoolean` 命中 false → `GlobalException(FORBIDDEN, "举报功能当前已关闭")`（服务端强拦截，不可绕） |
| BIZ-082 | P0 S | `im.risk.appeal.enabled=false` | 直接 `POST /risk/appeals` | `GlobalException(FORBIDDEN, "申诉功能当前已关闭")` |
| BIZ-083 | P1 F | 用户 P 有生效处罚 | `GET /risk/punishments/mine` | 返回 `List<RiskPunishmentView>`（`reportRpcService.activePunishments`） |
| BIZ-084 | P1 F | — | `POST /risk/appeals` {requestId,punishmentId,reason} | `reportRpcService.appeal(RiskAppealCommand)`；**申诉不过 riskGuard**（只过开关闸） |
| BIZ-085 | P2 B | — | requestId 长度 65 / targetId 129 / description 501 | Bean Validation 失败（`@Size` max 64/128/500）→ `PARAM_ERROR/400` |
| BIZ-086 | P2 B | 老快照缺该键 | 开关键不存在 | `getBoolean(...,true)` 默认 true（与客户端 clientConfig 默认口径一致） |

### 3.5 风控闸门接入（`BusinessRiskGuard`）——引用

`check(RiskScene scene, Long userId, String targetId, Map<String,String>)`：拦截动作 ∈ {CHALLENGE,REVIEW,THROTTLE,REJECT,BAN} → `GlobalException(TOO_MANY_REQUESTS 100429)`；RPC 失败 → 打开 5s 熔断并 fail-open。实际调用场景：`FRIEND_REQUEST`（加好友）、`GROUP_CREATE`（建群）、`GROUP_INVITE`（邀请）、`REPORT_SUBMIT`（举报）。**用例（频控阈值/熔断/降级）见 [`risk-domain/03`](../risk-domain/03-guards-integration.md) 的 RISK-GRD-015/016/018 等，本册不重复。** 仅保留一条对齐断言：

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| BIZ-090 | P1 F | 风控判 THROTTLE | 加好友/建群/邀请/举报任一 | 统一抛 `TOO_MANY_REQUESTS(100429)`（区别于开关关闭的 `FORBIDDEN`） |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| BIZ-100 | P0 S | 越权矩阵 | 群主/管理员/普通成员权限矩阵全覆盖（BIZ-045/046/051/055/061），无一处可被非授权角色触发 |
| BIZ-101 | P0 S | 身份可信 | body 自带 userId 被 `@CurrentUserId` 网关头覆盖；缺头/非数字头 fail-closed（`GlobalException`） |
| BIZ-102 | P1 C | 并发一致性 | 分布式锁 `lock:relationship:*` / `invite:{groupId}` 覆盖所有 mutation；并发邀请/踢人/双向好友创建结果一致 |
| BIZ-103 | P1 D | 通知降级 | im-message 不可达时业务操作不回滚（BIZ-074） |
| BIZ-104 | P2 P | 会话列表批量 | contacts/成员映射批量加载一次（避免 N+1），全量同步 batch-load-once |
| BIZ-105 | P2 X | 时间口径 | 申请/邀请 `expireTime` 与存储 `LocalDateTime` 均 UTC，跨 JVM 时区无偏移（见 `MappingConvertersTimeTest`） |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-business-service/src/test/java/com/xy/lucky/business/`）：

| 测试类 | 覆盖 |
|---|---|
| `service/impl/RelationshipServiceImplTest`（~20） | typed apply/request ID、自加拒绝、审批 typed friendship ID / 状态更新失败 / 已处理 / 非 target IDOR、备注落库/清除/仅本人通知/非好友拒、删好友双向、拉黑单向/幂等/自拉黑拒/仅本人、解黑、contacts 过滤黑名单/remark 取 relation |
| `service/impl/GroupServiceImplTest`（~19） | typed biz ID、审批模式建 pending vs 自由加直加、公告只发 1005、成员备注落库/清除/no-op/退群成员拒、成员映射回填自己备注+Redis 禁言态、转让失败回滚、群备注仅群主/昵称不发备注事件/昵称全群广播不落群消息 |
| `service/impl/ChatServiceImplTest`（~24） | typed session ID、单聊标题优先好友备注、拒自聊、列表空/全量/丢 null-id、已读推进游标+清未读+播 211/单调 readSeq/不支持类型/播失败容忍、更新设置无 flag→`CHAT_SETTING_REQUIRED`/失败→`CHAT_OPERATION_FAILED`、清空播 cleared/无会话→`CHAT_NOT_FOUND` |
| `service/impl/DeviceServiceImplTest`（4） | 在线设备保序映射、离线空、无 userId 空、登出仅本设备 |
| `service/impl/UserServiceImplTest`（2） | 拒浏览器本地 avatar URL、接受已持久化 avatar URL |
| `service/GroupViewAssemblerTest`（1） | `toGroupDetailVo` 基础映射 |
| `web/CurrentUserIdArgumentResolverTest`（3） | 可信头解析 42L、缺头 fail-closed、非数字 fail-closed |
| `exception/handler/GlobalExceptionHandlerTest`（1） | NPE → `INTERNAL_SERVER_ERROR(500)` |
| `domain/mapper/MappingConvertersTimeTest`（4） | epoch 转换时区无关、无损往返、UTC 挂钟、null 透传 |

**覆盖缺口与补测建议**：

- **P0**：`RiskReportService` 开关强拦截（BIZ-081/082 `FORBIDDEN`）**当前无单测**——建议补 `RiskReportServiceTest`（mock `SystemRuntimeConfigReader` 返回 false → 断言抛 `FORBIDDEN`；true → 断言透传到 `reportRpcService`）。
- **P0**：`BusinessRiskGuard` 熔断/fail-open 与拦截动作映射当前依赖 risk-domain 侧描述，业务模块内**无 Guard 单测**——补 5s 熔断窗口 + 拦截档→`TOO_MANY_REQUESTS`（对齐 RISK-GRD-001/004）。
- **P1**：`NotificationCenter` 无独立单测——补 `notifyGroupMembers` 扇出、私有字段仅本人多端（BIZ-072）、Dubbo 失败仅 warn（BIZ-074）。
- **P1**：控制器层（WebFlux）无 `@WebFluxTest`/契约测试——建议对 `RelationshipController`/`GroupController` 补参数校验（`@Size`/`@NotEmpty` 边界，BIZ-007/031/085）与端点契约冒烟。
- **P2**：`MuteService` / `MuteExpireListener` 无单测——补禁言写入/到期解除。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 好友申请去重/互相 pending/幂等 | BIZ-001/004/005/008/010 | `RelationshipServiceImplTest`（部分） |
| 审批 IDOR/过期/已处理 | BIZ-009/010/011 | `RelationshipServiceImplTest` |
| 拉黑幂等/仅本人 | BIZ-014/015/016 | `RelationshipServiceImplTest` |
| 群成员上限/角色权限矩阵 | BIZ-032/044~061 | `GroupServiceImplTest`（部分，权限矩阵需补边界） |
| 邀请审批模式分支 | BIZ-034/035/036/039~043 | `GroupServiceImplTest`（部分） |
| 通知私有字段仅本人 | BIZ-072/073 | `GroupServiceImplTest`（备注/昵称）；`NotificationCenter` 待补 |
| 举报/申诉开关强拦截 | BIZ-081/082 | **缺，待补 `RiskReportServiceTest`** |
| 风控闸门 | BIZ-090 | risk-domain RISK-GRD-*（引用） |
| 身份可信 fail-closed | BIZ-101 | `CurrentUserIdArgumentResolverTest` |
