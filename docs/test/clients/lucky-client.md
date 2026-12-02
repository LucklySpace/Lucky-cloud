# 桌面端 lucky-client 测试方案（短码 DTP）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `DTP-<3位序号>`；优先级 P0–P3；类型：功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> 风控举报/申诉不在此重复，见 [`risk-domain/04-client-desktop.md`](../risk-domain/04-client-desktop.md)（同短码 `RISK-DTP-*`），本册各小节仅注明入口位置。

---

## 1. 模块概览

- **职责**：Tauri + Vue3 + Pinia + Element Plus 桌面 IM 客户端。承载登录鉴权、单/群消息收发、联系人/群组、媒体上传下载、音视频通话、长连接、搜索、设置、通知，本地 SQLite 为消息/会话/成员权威存储（Rust `src-tauri/src/data`），前端为视图层。
- **关键组件**：
  - 入口/生命周期：`src/main.ts`、`src/App.vue`、`src/core.ts`（单例 `MainManager`：`initClient`/`teardown`/`sessionEpoch`/`MESSAGE_HANDLERS`/`bootstrapState`）、`src/router/index.ts`。
  - 状态：`src/store/modules/{user,chat,message,group,friends,search,call,setting,device,media}.ts`。
  - API 层：`src/api/index.ts`（`Http` 拦截器：Token 注入 / 401 单飞刷新 `refreshAccessToken` / `normalizeApiIds` / 签名 `Signer` / `X-Nonce`+`X-Timestamp`）。
  - 长连接：`src/netcore/{useWsClient,useNativeWsClient,useNativeWs}.ts` + Rust 内核 `src-tauri/src/netcore/{conn,codec,notify,mod}.rs`（连接/心跳/重连/落库全在 Rust）。
  - 协议契约：`src/constants/{MessageType,MessageContentType,CallType,CallResult,MessageCode,index}.ts`。
  - 关键工具：`utils/{apiIds,mediaCache,clientConfig,historySync,sessionIdCache,resumableUpload,TokenManager,Storage,connectRouting,Sign,Auth,deviceProfile}.ts`、`hooks/{useWsRequest,useChatInput,useAtMention,useMessageReport,useFileTransfer,useStorageSpace}.ts`。
- **上下游依赖**：经网关 `VITE_API_SERVER` 访问 im-auth/message/business/oss/live/lbs/log；WS `VITE_API_SERVER_WS`（im-connect）；本地 Tauri 插件（fs/sql/stronghold/store/updater/global-shortcut/os/process 等）与 Rust 命令（`invoke`）。
- **对外契约**：HTTP 端点见 `api/index.ts`；WS 信封码 `MessageType`（100/104/206-211/300-304/900/903/1000-1006）；返回码 `MessageCode`（拦截器：`SUCCESS`/`USER_OFFLINE`/`UNAUTHORIZED`/`FORBIDDEN`/`NOT_FOUND`/`INTERNAL_SERVER_ERROR`/`SERVICE_UNAVAILABLE`）。

## 2. 测试策略（本客户端）

| 层级 | 目标 | 工具 | 触发 |
|---|---|---|---|
| 单元 | 纯逻辑：`parseApiId`/`normalizeApiIds`、`nextHistoryCursor`、`markSendFailed`/`resendMessage`、`normalizeMessage`、`CallStateCursor`、`MessageQueue`/`RealtimeBuffer` | vitest（node/jsdom） | 每次提交 / CI |
| 契约 | 前后端码值对齐（`MessageType`/`MessageContentType`/`CallType`/`CallResult`）、i18n key 对齐、ID 出站字符串化 | vitest 静态断言 + `i18nKeys.spec.ts` | CI |
| 组件 | Pinia store（AutoImport mock harness）、登录/气泡/设置组件 | vitest + `@pinia/testing` | CI |
| 类型门禁 | `vue-tsc --noEmit`（`npm run type-check` / `build`） | vue-tsc | CI 必过 |
| E2E/手工 | 跨端联调：多端已读同步、离线补发、通话状态机、切号隔离、断网重连 | 真机拉起后端全栈 + 双客户端 | 版本回归 |
| 非功能 | 消息吞吐/会话列表广播、内存、断网恢复、多账号隔离、雪花精度 | `MessageQueue.storm.spec.ts` / `client-stress.spec.ts` + 手工 | 里程碑 |

**高风险区（P0 密度最高）**：401 令牌刷新单飞、切号数据隔离（`sessionEpoch`/`storage.setUser`）、乐观发送失败态（`SEND_FAILED(304)` 晚于 `ACK_RESP(301)`）、雪花 ID 出站字符串、WS 重连后 `REGISTER_SUCCESS` 触发离线补发、通话权威状态机 `seq` 防乱序。

---

## 3. 功能用例（按子域分表）

### 3.1 认证 / 登录

> 被测：`views/login/index.vue`、`store/modules/user.ts`、`api/index.ts`（`Login`/`LoginVerifySms`/`LoginVerify`/`Sms`/`GetSliderCaptchaChallenge`/`GetQRCode`/`CheckQRCodeStatus`/`RefreshToken`/`GetPublicKey`/`ChangePassword`）、`utils/{Auth(RSA),deviceProfile,TokenManager,Sign}.ts`。密码走 RSA 公钥加密（`rsa.rsaPublicData`），登录环境画像 `buildLoginDeviceProfile()`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-001 | P0 F | 登录页，公钥已加载 | 账号密码登录（`authType=form`，`principal`+`credentials`） | 密码经 RSA 加密上送 `api.Login`；`completeLogin` 落 token + userInfo，进入 `/message`，`bootstrapState=READY` |
| DTP-002 | P0 F | 登录页 | `GetPublicKey` 未就绪时点登录 | `initPublicKey` 先加载公钥再加密；加密失败自动刷新公钥并重试一次（`encryptRetry`），仍失败提示 `encryptFailed` 不发请求 |
| DTP-003 | P1 N | 登录页 | 用户名或密码留空 | `validateForm` 拦截，`ElMessage.warning`，不调 `api.Login` |
| DTP-004 | P0 F | 切到手机登录（`sms/phone`） | 输入合法手机号→滑块拖到底 | `GetSliderCaptchaChallenge` 返回 `challengeId+token`；滑块 HMAC-SHA256 签名（`signSliderCaptcha`：`challengeId\|phone\|distance\|durationMs\|track`）后 `api.Sms` 发码成功，进入 `code` 步骤并 60s 倒计时 |
| DTP-005 | P1 N | 手机登录 | 手机号非 `^1[3-9]\d{9}$` | `validateSmsPhone` 提示 `phoneFormatError`，不签发滑块 |
| DTP-006 | P1 B | 手机号已出滑块 | 修改手机号输入框 | `watch(principal)` 检测到号码变化→隐藏并 `resetSlider`，避免用旧号轨迹发码 |
| DTP-007 | P1 B | 滑块拖动中 | 拖动距离 < `sliderMax-4` 松手 | 未达终点 → `resetSlider`，不发码；`endSlider` 阈值边界 |
| DTP-008 | P2 B | 滑块轨迹采样 | 快速拖动 | `sampleSliderTrack` 采样去抖（Δx<2 且 Δt<16ms 跳过）、上限 32 点滚动窗口；`encodeSliderTrack` 追加终点 |
| DTP-009 | P0 F | 短信码步骤 | 输入 6 位 OTP（`el-input-otp` `@finish`） | 校验 `validateOtpChar` 仅数字；`login()` 以 `authType=sms` 提交 |
| DTP-010 | P0 F | 服务端判定新设备/异地 | 登录响应 `needVerify=true`+`ticket` | 走 `handleLoginChallenge`：`LoginVerifySms(ticket)` 发码→`ElMessageBox.prompt` 输 4-8 位→`userStore.verifyLogin(ticket,code)` 完成落地 |
| DTP-011 | P1 N | 二次验证弹框 | 输入错误验证码 | 保留弹框重输（`inputPattern`/`inputErrorMessage`）；`verifyLogin` 失败提示 `verifyFailed`，票据过期由 401 抛回 |
| DTP-012 | P1 F | 二次验证 | 弹框点取消 | `error==='cancel'` 静默返回，停留登录态不报错 |
| DTP-013 | P1 F | 切到扫码（`scan`） | `GetQRCode` 生成→3s 轮询 `CheckQRCodeStatus` | 状态机 `EXPIRED`/`SCANNED`/`AUTHORIZED`；`AUTHORIZED` 用 `extra.password` 走 `userStore.login` |
| DTP-014 | P2 B | 扫码 | 二维码超 `expireAt`（默认 3min） | 轮询检测过期→提示 `expired`→自动 `requestQRCode` 重取 |
| DTP-015 | P2 D | 扫码轮询 | 轮询期间网络抖动 | catch 不停止轮询（注释「Network errors should not stop polling」） |
| DTP-016 | P0 F | 任意接口 401 | access 过期触发 401 | `api/index.ts` `refreshAccessToken` 单飞：并发 401 共享一次刷新，`X-Refresh-Token` 刷新后原请求自动重试一次 |
| DTP-017 | P0 F | refresh 也失效 | 刷新返回空/refresh 过期 | 发 `Events.SESSION_EXPIRED`→user store `forceLogout`，回到登录页，不卡死 |
| DTP-018 | P1 F | 已登录 | `userStore.refreshToken()`（被动/主动） | `RefreshToken` 更新 token + `wsUpdateToken`；`resolvedUserId` 回退链 `res.userId→userInfo→storage→parseJwtSub` |
| DTP-019 | P1 F | 已登录 | `ChangePassword` | `PUT /auth/api/v1/auth/password` 成功；错误由拦截器统一提示 |
| DTP-020 | P0 F | 主动登出 | `userStore.logout()` | 调 `api.Logout`（GET）→发 `Events.SESSION_TEARDOWN`→`MainManager.teardown`；回登录页 |
| DTP-021 | P0 S | 已登录 A | 切换到账号 B 登录 | `initClient` 检测 `initializedUserId!==B`→先 `teardown` 再重建；`storage.setUser`（键 `u:{userId}:{key}`）物理隔离，A/B 草稿/emoji/config 不串号（见 3.11） |
| DTP-022 | P0 S | 切号 | A 的在途异步回调在 B 登录后到达 | `sessionEpoch` 递增使旧会话回调被 `ownTokenGuard` 丢弃（core.ts `token.epoch===sessionEpoch`） |
| DTP-023 | P1 S | 已登录 | token 读取异常（Stronghold 未就绪） | 请求拦截器 try/catch 兜底：不带 Authorization 发出，交由 401 处理，链路不卡死 |
| DTP-024 | P1 F | App 冷启动 | 有持久化 token | `userStore.initSession`：`tokenManager.getAccess` 有效则恢复 userId（`storage.get('userId')`→`parseJwtSub` 回退）+ `loadCachedProfile` |
| DTP-025 | P2 X | 平台差异 | macOS vs Windows 登录窗 | macOS 用原生红绿灯（`isMacPlatform` 隐藏 `System` 控件），Win/Linux 显示自绘窗控 |

### 3.2 会话与消息收发

> 被测：`store/modules/message.ts`、`store/modules/chat.ts`、`core.ts`（`MESSAGE_HANDLERS`/`handleChatMessage`）、`hooks/useWsRequest.ts`（`wsRequestRegistry`，`DEFAULT_TIMEOUT=15s`）、`models/chatMessage.ts`（`normalizeMessage`）。消息信封 `SINGLE_MESSAGE(1000)`/`GROUP_MESSAGE(1001)`；受理回执 `ACK_RESP(301)`；业务失败 `SEND_FAILED(304)`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-030 | P0 F | 单聊会话打开 | 发文本（`sendMessage`→`send`→`api.SendSingleMessage`） | `insertOptimisticMessage` 先入内存（`sendStatus='sending'`，`messageId=messageTempId`）；收 `ACK_RESP` 后 `upsertOrderedWindowed` 按 `messageTempId` 认领替换为真实 `messageId/sequence` |
| DTP-031 | P0 F | 群聊会话 | 发文本 | 走 `api.SendGroupMessage`；`isSingle(chat)` 判定信封码 1000/1001 正确 |
| DTP-032 | P0 F | 发送后 | 收到对端消息（`handleChatMessage`） | 归一化入库并渲染；同 `messageId` 去重（客户端本就去重按序，见 im-outbox 约定） |
| DTP-033 | P0 B | 发送 | `requestId`（=`messageTempId`）契约 | 上行必带 `messageTempId`（既是 `requestId` 也是占位认领键）；缺失会被服务端回填成 `messageId` 导致占位永卡 `sending`（`send()` 注释 L327-329） |
| DTP-034 | P0 N | 群含敏感词/被禁言/拉黑 | 发消息，`ACK_RESP` 先到、随后 `SEND_FAILED` | `markSendFailed(requestId,reason)` 直接把气泡置 `failed`（守卫 `messageId===tempId` 才生效）+ 首次失败 `ElNotification`；不静默停在「已发送」 |
| DTP-035 | P0 F | 有失败气泡 | 点重发 | `resendMessage(messageTempId)`（`handleResendMessage`）：沿用原 `messageTempId`，认领语义不变，重新 `send` |
| DTP-036 | P1 B | 发送 | 15s 内无任何回执 | `wsRequestRegistry.track` 超时 reject（`WS 请求超时`），气泡落失败态可重发 |
| DTP-037 | P1 B | 断线期间发消息 | WS 未连 / `state.connected=false` | 发送失败入队/落失败；恢复后可重发（不静默丢） |
| DTP-038 | P1 C | 快速连发 N 条 | 连续 `sendMessage` | 每条独立 `messageTempId`，占位互不覆盖；`markSendStatus` 按 tempId 定位（`messageList.findIndex`） |
| DTP-039 | P0 F | 撤回自己消息（2min 内） | 触发 `MESSAGE_RECALL`→`recallMessage`→`api.RecallMessage` | `MESSAGE_OPERATION(1006)` + `RECALL_MESSAGE(453)`；本地气泡转「已撤回」，含「重新编辑」回填（`MESSAGE_REEDIT`） |
| DTP-040 | P0 F | 对端撤回 | 收 `1006` 且非 `TYPING(457)` | `handleReCallMessage(IMessageAction.fromPlain)`→本地标记撤回 |
| DTP-041 | P1 N | 撤回超时/开关关 | `clientConfig` `message.recall.timeout-sec` / `im.message.recall.enabled=false` | 超窗或关闭时撤回入口不可用/被拒（`RECALL_ENABLED`/`RECALL_TIMEOUT_SEC`） |
| DTP-042 | P1 B | 超长文本 | 输入超 `im.message.max-length`（`MESSAGE_MAX_LENGTH`） | 前端按 `getConfigInt` 限长，超限拦截 |
| DTP-043 | P1 F | 复合消息 | 发图文混排（`COMPLEX(500)`/多 `IMessagePart`） | `sendMessageToSomeone`/`buildPayload` 按 part 逐条构造并发送 |
| DTP-044 | P1 F | 转发 | `forwardMessages`（逐条/合并 `MERGE_MESSAGE(459)`+可选留言） | `pickForwardableBody` 提取可转发体；多目标会话并发送达 |
| DTP-045 | P1 F | 引用/回复 | `MESSAGE_REPLY` 事件→输入区带 `replyMessage` | 回复不占内容类型（内嵌 `replyMessage`）；`ReplyQuote.vue` 渲染 |
| DTP-046 | P2 F | 正在输入 | 输入触发 `sendTyping`（节流 3s，`TYPING(457)`） | 对端收 `1006`+`457`→`handleApplyTyping`；5s 过期自动清（`TYPING_EXPIRY`） |
| DTP-047 | P2 B | typing 节流 | 5s 内连续输入 | `TYPING_THROTTLE=3000` 内不重复发；`typingTimers` 到期清 |

### 3.3 消息类型契约（IMessageType / 内容类型）

> 被测：`constants/MessageType.ts`、`constants/MessageContentType.ts`、`components/Bubble/*.vue`、`CallType.ts`/`CallResult.ts`。每种气泡组件对应一个内容类型码，渲染分发在 `Bubble`。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-048 | P0 C | 逐码核对 `MessageType` 与后端 `IMessageType` | 100/101/102/103/104/105/106/107、200-211、300/301/304、900/903、1000/1001/1002/1005/1006 全对齐（线缆契约，勿变） |
| DTP-049 | P0 C | 逐码核对 `MessageContentType` 与 `IMessageContentType.java` | TIP0/TEXT1/IMAGE100/GIF101/VIDEO110/AUDIO120/STICKER130/FILE200/LOCATION300/LOCATION_SHARE301/FORWARD340/群操作400-421/消息操作450-459/COMPLEX500/CALL_RECORD600 |
| DTP-050 | P1 F | 各内容类型气泡渲染 | `text/image/video/audio/file/sticker/location/complex/callRecord/groupInvite/tip/ForwardCard/ReplyQuote` 各自渲染无错位；`getMessageContentTypeByCodeOrDefault` 未知码回退 `UNKNOWN(999)` |
| DTP-051 | P1 B | 区间判定函数 | `isTextType(1-99)`/`isMediaType(100-199)`/`isFileType(200-299)`/`isRichMediaType(300-399)` 边界值 N/N±1 正确 |
| DTP-052 | P2 F | 位置消息接收 | 桌面端只收不发位置（`location.vue`）；`LbsStaticMapUrl` 静态图，供应商无静态图 404→`onerror` 占位降级 |

### 3.4 历史同步 / 游标 / 多端已读

> 被测：`utils/historySync.ts`（`nextHistoryCursor`）、`chat.ts`（`handleApplyReadCursor`/`applyReadCursor`）、`api.GetSingleMessageList`/`GetGroupMessageList`（`normalizeMessageHistoryQuery`+`extractListItems`）、`friends.ts`/`chat.ts` 会话同步。已读游标 `READ_CURSOR_UPDATED(211)`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-055 | P0 F | 本地无消息 | 进会话拉历史 | 从 `cursor=0` 全量恢复；`sequence>minSequence ASC LIMIT` 前向分页 |
| DTP-056 | P0 F | 本地有消息 | 增量追平 | 从本地 max `sequence` 起拉；`nextHistoryCursor` 决定续拉 |
| DTP-057 | P0 B | 分页终止 | 某页 `pageMax<=cursor` | `done=true`（防死循环，条件①） |
| DTP-058 | P0 B | 分页终止 | `pageSize<pageLimit`（不足一页） | `done=true, nextCursor=pageMax`（到末尾，条件②） |
| DTP-059 | P1 B | 空页 | `pageSize=0` | 调用方直接停止，不进入 `nextHistoryCursor`（已有 `historySync.spec.ts`） |
| DTP-060 | P0 F | 多端同账号 | 另一端已读某会话 | 本端收 `211`→`handleApplyReadCursor` 更新本地 `readSeq`+未读清零（未读用 max(readSeq,sequence) 非减法，防序号空洞虚高，chat.ts L391） |
| DTP-061 | P0 F | 离线重登 | A 发/B 离线，B 重登 | 全量会话同步（`refreshChatSessions`）补齐低序号/新会话，再 `syncHistory` 拉齐（多设备历史同步 bug 修法） |
| DTP-062 | P1 F | 会话列表 | `api.GetChatList`（无 LIMIT，全量） | 会话列表完整；`chat.ts` `upsert`/`scheduleSort` 局部更新+批量排序 |

### 3.5 表情 / 贴纸 / @提及

> 被测：`components/Sticker/index.vue`、`components/Bubble/sticker.vue`、`utils/stickerRegistry.ts`、`utils/twemoji.ts`、`hooks/useAtMention.ts`、`components/Atdialog`、`api.GetEmojiInfo`/`GetEmojiInfoBatch`/`GetEmojiPackItems`/`Get/CollectedPacks`/`AddFavoriteSticker`。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-063 | P1 F | 发贴纸（`STICKER(130)`，body `{id,url,name}`） | 消息体内嵌 url（0 RPC）；`sendOnePart` sticker 分支构造 |
| DTP-064 | P1 F | 收多条贴纸消息 | `stickerRegistry` 去重/微批量→`GetEmojiInfoBatch` 合并解析（高并发热路径优化） |
| DTP-065 | P2 F | 收藏平台表情包 / 单图 | `CollectEmojiPack`/`AddFavoriteSticker`（url 必填，先经 im-oss 上传） |
| DTP-066 | P1 F | emoji 跨平台渲染 | `twemoji.ts` 码点算法图片化，避免系统字体差异；原生回退 |
| DTP-067 | P1 F | 群聊 @提及 | `useAtMention` 选人→上行带 `mentionedUserIds` | `normalizeApiIds` 的 `DEFAULT_ID_ARRAY_KEYS` 把 `mentionedUserIds` 逐项字符串化 |
| DTP-068 | P2 N | @全体被策略禁止 | 无 @全体权限时 | 后端 gate 拦截（群成员策略），前端不误报成功 |

### 3.6 联系人 / 好友

> 被测：`store/modules/friends.ts`、`views/contact/index.vue`、`components/UserPopover/index.vue`、`api.GetContacts`/`GetGroups`/`GetNewFriends`/`RequestContact`/`ApproveContact`/`DeleteContact`/`SearchContactInfoList`/`GetContactInfo`/`UpdateFriendRemark`。好友增量游标 `friend_last.sequence`（Rust invoke）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-070 | P1 F | 联系人页 | 加载好友（`loadContacts`） | 增量：`friend_last` 取本地 `sequence`→`GetContacts({userId,sequence})`→`toFriendEntities` 落库 |
| DTP-071 | P1 F | 搜索用户 | `handleSearchFriendInfo(keyword)`→`SearchContactInfoList` | 返回 `extractListItems` 列表；空/无结果不报错 |
| DTP-072 | P1 F | 发起好友申请 | `handleAddContact`→`RequestContact` | 成功；受频控（`FRIEND_REQUEST`）时后端 `TOO_MANY_REQUESTS`，提示不误报 |
| DTP-073 | P1 F | 好友申请列表 | `loadNewFriends`→`GetNewFriends`；审批 `handleApproveContact(status)`→`ApproveContact` | 接受/拒绝（`FriendRequestStatus` 0/1/2）；`getTotalNewFriends` 角标更新 |
| DTP-074 | P1 F | 删除好友 | `handleDeleteContact(chat)`→`DeleteContact` | 本地 `contacts`/会话同步移除（按 `friendId` 定位 idx） |
| DTP-075 | P1 B | 改备注 | `updateFriendRemark(friendId,remark)`（`MAX_REMARK_LEN=30`） | 超长截断/拦截；空值转 undefined；发 `FRIEND_REMARK_UPDATED`；`UpdateFriendRemark` 持久化 |
| DTP-076 | P2 F | 好友详情卡 | `UserPopover` 打开他人卡 | 展示资料；举报入口见 `RISK-DTP-001`（本册不重复） |
| DTP-077 | P3 X | 自己的卡 | `isMe` | 不显示举报按钮（`RISK-DTP-002`） |

### 3.7 群组（创建 / 邀请 / 成员 / 设置）

> 被测：`store/modules/group.ts`、`components/ChatDetail/{group,GroupNoticeBanner}.vue`、`api.CreateGroup`/`InviteGroupMember`/`ApproveGroup`/`GetGroupMember`/`GetGroupInfo`/`KickGroupMember`/`SetGroupAdmin`/`TransferGroupOwner`/`SetGroupJoinMode`/`MuteGroupMember`/`MuteAllGroupMembers`/`UpdateGroupMember`/`UpdateGroupInfo`/`SetGroupAnnouncement`/`DismissGroup`/`QuitGroups`/`ListGroupInviteRequests`。群操作信封 `GROUP_OPERATION(1005)`；角色 `GroupMemberRole`、入群方式 `GroupJoinMode`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-080 | P0 F | 选若干好友 | 创建群（`CreateGroup`，`normalizeGroupBody`） | 成功建群并进入会话；受 `GROUP_CREATE` 频控时提示不误建 |
| DTP-081 | P1 F | 群内 | 邀请成员（`inviteMembers`→`InviteGroupMember`） | `normalizeInviteMemberIds` 去重+字符串化；免审批直接入群，需审批走申请流 |
| DTP-082 | P1 F | 群主/管理员 | 邀请/入群审批（`ListGroupInviteRequests`→`ApproveGroup`；`GROUP_INVITE_APPROVE` 事件） | 审批通过/拒绝；`approveInvite` 经 core `onGroupInvite` resolve/reject |
| DTP-083 | P0 F | 成员列表 | 加载（`syncMembersFromServer`/`loadMembers`，含本地缓存 `member_by_group`） | 成员按角色排序（`roleRank` OWNER<ADMIN<MEMBER）；O(1) 查成员 |
| DTP-084 | P1 F | 群主 | 设/取消管理员（`SetGroupAdmin`）、移交群主（`TransferGroupOwner`） | 角色变更；`applyGroupOperation` 就地更新 + 灰条系统消息插入（微信同款） |
| DTP-085 | P1 F | 管理员 | 踢人（`KickGroupMember`） | 成员移除；被踢方收 `1005`/`KICK_FROM_GROUP(404)` |
| DTP-086 | P1 F | 群设置 | 单人禁言（`MuteGroupMember`）/全员禁言（`MuteAllGroupMembers`） | `MUTE_MEMBER(415)`/`MUTE_ALL(417)`；禁言态发消息被 gate 拦（见 3.2 DTP-034） |
| DTP-087 | P1 F | 群资料 | 改群名/公告（`UpdateGroupInfo`/`SetGroupAnnouncement`） | 发 `GROUP_RENAMED`/`GROUP_NOTICE_CHANGED`；`GroupNoticeBanner` 更新 |
| DTP-088 | P1 F | 入群方式 | `SetGroupJoinMode`（`GroupJoinMode` 0/1/2 FORBIDDEN/APPROVAL/FREE） | 设置生效，申请流按方式走 |
| DTP-089 | P1 F | 群主 | 解散（`DismissGroup`）/成员退群（`QuitGroups`） | `REMOVE_GROUP(420)`/`LEAVE_GROUP(403)`；本地会话/成员清理 |
| DTP-090 | P2 N | 无权限成员 | 尝试踢人/改公告 | 后端拒绝，前端不出现越权成功态 |
| DTP-091 | P2 F | 举报群 | 群设置危险区「举报群」 | `targetType=GROUP`（`RISK-DTP-005`，本册不重复） |

### 3.8 媒体（图片 / 语音 / 文件 上传下载 / 续传 / 缓存）

> 被测：`api.UploadImage`/`UploadAudio`/`UploadFile`/`UploadAvatar`、`utils/resumableUpload.ts`（`resumableUploadFile`/`PART_SIZE=8MB`）、分片 `Check/Init/Merge/CheckFileExists/GetFileMd5`、预签名 `GetImage/AudioPresignedPutUrl`、`hooks/{useFileTransfer,useFile}.ts`、`utils/mediaCache.ts`（`MediaCacheEngine`）、Rust `media_download`。OSS `identifier` = 内容 md5（`withOssIdentifier`/`ossCommand`）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-100 | P0 F | 会话 | 发图片（小文件走 `UploadImage`） | `identifier` 为内容 md5；上传成功入库并渲染 `image.vue` |
| DTP-101 | P0 F | 会话 | 发语音（`UploadAudio`） | 录音（`useAudioPlayer`/`record`）→上传→`audio.vue` 气泡；受 `im.message.voice.enabled` 门控 |
| DTP-102 | P0 F | 会话 | 发大文件（≥`PART_SIZE`） | `resumableUploadFile`：`CheckMultipartUpload`（权威进度）→缺片预签名 PUT 直传 S3→`MergeMultipartUpload`（POST，identifier 作 query 无 body） |
| DTP-103 | P0 B | 上传中断 | 断网后重试同文件 | `check` 为权威：已传分片跳过，仅补缺片（`undoneChunkMap`）；`PART_SIZE` 固定常量→无状态续传 |
| DTP-104 | P1 F | 秒传 | 重复上传已存在文件 | `CheckFileExists`/秒传只命中已完成，直接返回地址不重传 |
| DTP-105 | P1 B | md5 契约 | `identifier` 必须内容 md5 | 非内容 md5 会发错文件（对齐移动端契约）；`GetFileMd5` 计算 |
| DTP-106 | P0 F | 收到媒体消息 | 下载（Rust `media_download` 统一走） | 支持 Range 断点续传；`.part` 镜像 |
| DTP-107 | P0 F | 媒体缓存 | `mediaCache.resolveSrc(url,category)` | 分用户 `appCacheDir/media/{userId}`；稳定 md5 key（剥签名）；命中不重下 |
| DTP-108 | P0 S | 切号 | A 缓存的媒体 B 不可见 | `mediaCache.init(userId)` 按 userId 分桶；A/B 物理隔离 |
| DTP-109 | P1 B | 缓存配额 | 缓存超 `DEFAULT_QUOTA_MB=1536`（可 `setQuotaMB`，下限 64） | `enforceQuota` LRU 驱逐（`lastTouch`）；`evicting` 幂等锁防并发 |
| DTP-110 | P1 F | 设置 | 查看/清理缓存 | `mediaCache.stats()` 统计；`mediaCache.clear(category?)` 清理（见 3.10） |
| DTP-111 | P1 F | 预览 | 图片/文件预览（`views/preview/{media,file}.vue`） | `useImagePreviewControls`（已有 spec）缩放/旋转；`FilePreview` 支持 docx/xlsx/pdf |
| DTP-112 | P2 N | 上传被防毒/频控拦 | `FILE_UPLOAD` 频控或扫描未过 | 后端 `TOO_MANY_REQUESTS`/未过不发地址；前端提示失败不误发 |

### 3.9 音视频通话（信令 / 状态机）

> 被测：`store/modules/call.ts`、`views/call/{single,group,accept}.vue`、`views/call/services/{meetRoom,callIdentity,callStateCursor,callTermination,rtc,videoQualityPolicy,audio/VoiceProcessor}`、`constants/{CallType,CallResult}.ts`。信封 `VIDEO_MESSAGE(1002)`；子信令 `CallType` 700-712；权威状态帧 `RTC_CALL_STATE(710)`；媒体走 LiveKit。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-120 | P0 F | 单聊在线好友 | 发起语音/视频（`handleCreateCallMessage`） | 先 `GetOnline` 探测→`_createAndReadyWindow('/singlecall')`→发起信令；对方离线走 `RTC_OFFLINE(708)` |
| DTP-121 | P0 F | 被叫 | 收 `1002`→`handleCallMessage` | 弹接听窗（`accept.vue`）；UI 弹出后回 `RTC_RINGING(709)`（上行回执） |
| DTP-122 | P0 F | 通话中 | 收权威状态帧 `handleCallState(CallStateFrame)` | 客户端只渲染服务端 `sessionState`（INVITING/RINGING/ESTABLISHING/ACTIVE/ENDED），不自己推导 |
| DTP-123 | P0 B | 乱序帧 | 同 `callId` 收到旧 `seq` 帧 | `CallStateCursor` 按 callId 记录 `lastSeq`，旧帧直接丢弃（`_classifyFrameSeq`；proto Long→字符串须 `Number()` 归一） |
| DTP-124 | P1 B | 陈旧帧 | 超 `ACTIVE_CALL_STALE_MS=90s` 的帧 | `_shouldIgnoreFrame` 按 `timestamp` 判陈旧丢弃 |
| DTP-125 | P0 F | 被叫接听 | `_emitLocalAcceptIntent` | 进房 LiveKit（`meetRoom`）；`ESTABLISHING` 起下发 `mediaSession`（仅本人份）喂 `createRtcProvider` |
| DTP-126 | P1 F | 拒接 | `_sendRejectSignal`（`CallLeaveReason.REJECT`） | `RTC_REJECT(703)`；记录气泡 `CALL_RECORD(600)` `REJECTED(2)` |
| DTP-127 | P1 F | 取消/挂断/超时 | leave 携带原因 | `CANCEL/HANGUP/TIMEOUT`→`CallResult` `CANCELED(1)`/`COMPLETED(0)`/`NO_ANSWER(3)`；服务端分不清主叫取消/被叫拒接，靠客户端 leave 告知 |
| DTP-128 | P1 F | 断线重连 | 久无帧 | `RTC_STATE_SYNC(711)` 拉当前快照，服务端重发最新帧 |
| DTP-129 | P2 F | 通话中切语音 | `RTC_SWITCH_TO_VOICE(712)` | 会话 `mediaType` 降级 voice，双方关摄像头 |
| DTP-130 | P1 F | 多方在一端已接 | `_reconcileAnsweredElsewhere` | 已在别端接听→本端收敛，不重复弹窗 |
| DTP-131 | P2 N | 忙线 | 通话中来新呼叫 | `BUSY(5)`「对方忙线中」 |
| DTP-132 | P2 N | 通话被风控拦 | `CALL_START` 命中 | 信令 `CODE_REJECTED`→`RTC_FAILED(705)`；前端提示失败（`RISK` 接入，本册不重复） |

### 3.10 长连接可靠性（netcore Rust WS / 重连 / 心跳 / 补发）

> 被测：`netcore/{useWsClient,useNativeWsClient}.ts`、Rust `src-tauri/src/netcore/conn.rs`（`BACKOFF_BASE_MS=1000`/`BACKOFF_MAX_MS=30000`/`BACKOFF_EXP_CAP=10`/`HEARTBEAT_MISS_TOLERANCE=2`/half-jitter）、`core.ts`（`initWebSocketResilient` `MAX_ATTEMPTS=8`、`onReconnect`→`resetReplayGate`→`REGISTER_SUCCESS`→`triggerOfflineReplay`）、`utils/connectRouting.ts`（`loadWsEndpoints` 多端点）、`api.ReplayOfflineMessages`/`AcknowledgeMessage`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-140 | P0 F | 已登录 | 建连（`connect(urls,{payload:REGISTER,heartbeat:206,interval,protocol})`） | 多端点 uid+token 拼入 URL（`loadWsEndpoints`）；`REGISTER_SUCCESS(209)`→`markRegistered`+`triggerOfflineReplay` |
| DTP-141 | P0 D | 刷新页/token 过期 | `getAccess` 返回 null 建连失败 | `initWebSocketResilient` 退避重试：`delay=min(1000*2^attempt,15000)`，先触发一次 `refreshToken`；连败 8 次降级离线 |
| DTP-142 | P0 F | 连接被切断 | 网络恢复 | Rust 指数退避 half-jitter 自动重连（`BACKOFF_BASE/MAX/EXP_CAP`）；`onReconnect`→`resetReplayGate`，等 `REGISTER_SUCCESS` 再补发（避免注册前补发丢失） |
| DTP-143 | P0 B | 半开连接 | 心跳连续未回 | 漏 `HEARTBEAT_MISS_TOLERANCE=2` 个心跳判死→重连（`conn.rs` L394-411 心跳 tick + miss 容忍） |
| DTP-144 | P0 F | 重连后 | 收 `REGISTER_SUCCESS` | 触发一次离线补发（`ReplayOfflineMessages`，带 `deviceType`）；per-user 补投为权威主链路 |
| DTP-145 | P1 F | 收消息 | 送达确认 | `AcknowledgeMessage({messageId})`（`normalizeMessageAck`+`deviceType`）；上行送达靠应用层 ack + HTTP 兜底 |
| DTP-146 | P0 S | 切号/登出 | `teardown` 递增 `sessionEpoch` | 建连过程中切号→`epoch!==sessionEpoch` 立即停手，绝不为错误会话建连（core.ts L646/654） |
| DTP-147 | P1 F | 强制下线 | 收 `FORCE_LOGOUT(104)` | `forceLogout`（「账号在其他设备登录」）；断连回登录 |
| DTP-148 | P1 F | 令牌轮换 | 收 `REFRESH_TOKEN(103)` | `refreshToken`→`wsUpdateToken` 热更新连接 token 不断连 |
| DTP-149 | P2 D | 休眠唤醒 | WebView 休眠期到达消息 | Rust 直落 canonical；唤醒/重连后服务端离线补发 + `onReconnect` 刷新视图（netcore 设计） |
| DTP-150 | P1 C | 上行送达并发 | 多条同 `requestId`（异常场景） | `wsRequestRegistry` 同 requestId 覆盖清理旧 promise，避免悬挂（useWsRequest L39-40） |
| DTP-151 | P2 F | 内嵌浏览器/子窗口 | 销毁子窗口前 `send` | `send` Promise 在交给 Rust 出站队列后 resolve，避免控制信令丢失 |

### 3.11 初始化生命周期（sessionEpoch / 二次登录 WS 复活 / 数据隔离）

> 被测：`core.ts`（`MainManager`：`initClient`/`teardown`/`sessionEpoch`/`initializedUserId`/`bootstrapState`/`ownTokenGuard`）、`Events.SESSION_TEARDOWN`/`SESSION_EXPIRED`、`utils/Storage.ts`（`setUser`/`getUser`，键 `u:{userId}:{key}`）、`utils/sessionIdCache.ts`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-160 | P0 F | 登录成功 | `initClient(userId)` | `bootstrapState` UNAUTHENTICATED→…→READY；`initializedUserId` 认领；WS/队列/监听器建立 |
| DTP-161 | P0 F | 登出后二次登录 | 登出→再登录同账号 | `teardown` 把 `initializedUserId` 归零，二次 `initClient` 走完整初始化并重连 WS（修复二次登录 WS 死链） |
| DTP-162 | P0 F | teardown 订阅 | 多次 teardown | `SESSION_TEARDOWN` 仅构造时订阅一次且永不随 teardown 移除（否则登出后收不到下次拆除，L311-317） |
| DTP-163 | P0 S | 切号 | A→B | `initClient` 检测到不同 userId 先 `teardown` 再建；B 完成后 `initializedUserId=B` |
| DTP-164 | P0 S | 数据隔离 | A/B 分别有草稿/最近 emoji/搜索历史/clientConfig | `storage.setUser` 分桶隔离；`sessionIdCache`/`recent_emojis`/`search_history` 不串号（收口单一口径） |
| DTP-165 | P1 B | 初始化中途切号 | init 期间发生 teardown | `epoch!==initEpoch`→不认领、回收，避免旧会话复活（L397-404） |
| DTP-166 | P1 D | init 失败 | 网络/RPC 失败 | `initializedUserId=null` 归零（即便清理出错，L500-505），允许重试；`bootstrapState=FAILED/DEGRADED` |
| DTP-167 | P1 F | 迟到回调 | 旧会话异步结果在新会话到达 | `ownTokenGuard`（`token.epoch===sessionEpoch && token.userId===当前`）丢弃过期结果 |

### 3.12 雪花 ID 出站契约（parseApiId / normalizeApiIds）

> 被测：`utils/apiIds.ts`（`parseApiId`/`toApiIdString`/`normalizeApiIds`，`DEFAULT_ID_KEYS`/`DEFAULT_ID_ARRAY_KEYS`）、`api/index.ts` 请求拦截器（对 `config.data`/`config.params` 统一 `normalizeApiIds`）。已有 `apiIds.spec.ts`/`jwt.spec.ts`。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-170 | P0 B | 纯十进制整数串 ID | `parseApiId('674...')` 原样保留字符串（雪花不丢精度） |
| DTP-171 | P0 B | number 型 ID | `parseApiId(674...)`→`BigInt(trunc).toString()`；非有限数→undefined |
| DTP-172 | P0 B | SQLite REAL `%.15g` 科学计数法 `"6.74e+17"` | 还原为合法十进制整数串（避免后端 `Long` 反序列化 400），不原样透传 |
| DTP-173 | P0 F | 出站请求体 | 拦截器对白名单键（fromId/toId/userId/groupId/messageId/... `id`）字符串化 |
| DTP-174 | P0 F | 数组 ID 键 | `memberIds`/`userIds`/`targetUserIds`/`mentionedUserIds` 逐项 `parseApiId`，过滤 undefined |
| DTP-175 | P1 B | 嵌套对象 | 递归 `normalizeApiIds`，深层 ID 同样规范化 |
| DTP-176 | P1 B | WS 上行 ID | `toApiIdString`：proto 编码字符串走 `string_value`，>2^53 雪花必须字符串（避免 double 丢精度） |
| DTP-177 | P1 S | 举报 requestId | 纯数字串才被保留；非数字串（UUID）会被拦截器丢弃（`RISK-DTP-014`，本册不重复） |
| DTP-178 | P2 B | 空/null | 空串/null→undefined，不产生非法字段 |

### 3.13 搜索（FTS）

> 被测：`store/modules/search.ts`（`searchFriends`/`searchGroups`/`searchMessages`/`searchChatHistory`/`tokenizeQuery`）、`components/Search/index.vue`、Rust `invoke('message_search_in_chat')`/`message_search_aggregate`（FTS5，分词移 isolate）。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-180 | P1 F | 顶栏搜索关键词 | `searchFriends`/`searchGroups` 本地库过滤（`friend_list`/`group_list`，按 owner） |
| DTP-181 | P1 F | 全局消息搜索 | `searchMessages`→`message_search_aggregate` 聚合会话（上限 `MAX_RESULT_GROUPS=200`）+ `chat_list` 关联展示 |
| DTP-182 | P1 F | 会话内搜索 | `searchChatHistory`→`message_search_in_chat`（分页 offset/total）；群成员名映射 |
| DTP-183 | P2 B | 中文分词 | `tokenizeQuery` 用 `Segmenter.segment`（isolate）；空/纯符号 query 返回空 |
| DTP-184 | P2 S | 高亮/转义 | 关键词高亮转义，防注入（Search 竞态护栏） |
| DTP-185 | P2 S | 切号 | 搜索按 `currentOwner()`（当前 userId），不跨账号 |

### 3.14 设置（清空记录 / 清缓存 / 存储统计 / 截图 / 设备）

> 被测：`views/setting/index.vue` + `components/Setting/{General,StorageManageDialog,FileManagement,Devices,Theme,Notification,Shortcut,Profile,About,Plugins,LanguageDownload,RiskAppeal}.vue`、`hooks/{useStorageSpace,useGlobalShortcut}.ts`、`views/screen/index.vue`、`api.ClearChat`/`GetDeviceList`/`LogoutDevice`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DTP-190 | P0 F | 会话 | 清空聊天记录（`General.handleClearChat`→`api.ClearChat`） | 确认框→推进已读游标、清零未读、清本地（不删服务端存档）；成功 toast |
| DTP-191 | P1 N | 清空记录 | 弹框取消 | 不执行，无副作用 |
| DTP-192 | P1 F | 存储管理 | 打开 `StorageManageDialog`（`useStorageSpace`：`info`/`refresh`/`formatBytes`） | 展示磁盘/缓存统计（真实字节，非假百分比）；`mediaCache.stats()` |
| DTP-193 | P1 F | 清缓存 | 触发清理 | `mediaCache.clear()` 释放；truncate/百分比正确（曾有真 bug 修复） |
| DTP-194 | P1 F | 已登录设备 | `Devices`→`GetDeviceList({userId,deviceType})` | 列出此刻在线的端（读在线注册表，非历史），标记「本机」 |
| DTP-195 | P1 F | 设备 | 踢某端下线（`LogoutDevice`） | 该端收 `104 FORCE_LOGOUT` 断开；`DEVICE_LIST_CHANGED(903)` 刷新 |
| DTP-196 | P1 F | 截图 | 触发截图（`views/screen`，`screen:dispose` 事件） | 「先截屏后显示」正确设计；工具（画笔/矩形/箭头/马赛克/撤销重做）可用；macOS `setFullscreen` 坑规避 |
| DTP-197 | P1 F | 快捷键 | `Shortcut` 配置+`useGlobalShortcut` | 应用内匹配生效；`setting` store 持久化 `shortcuts` |
| DTP-198 | P2 F | 主题 | `Theme`（light/dark/auto，`setting.theme`/`getIsDark`） | 切换即时生效；`useThemeColor` 应用变量；持久化 |
| DTP-199 | P2 F | 语言下载 | `LanguageDownload`（`i18n/LanguageManager`） | 可下载/切换额外语言包，写入 AppData |

### 3.15 通知

> 被测：`utils/nativeNotify.ts`（权限门控）、`utils/notify.ts`（`showDesktopNotification`→invoke `show_notification`）、`utils/businessNotification.ts`、`components/Notification`、core `handleSystemNotification`/`handleBusinessNotification`、`Events.OPEN_CHAT`。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-200 | P1 F | 收系统通知 `SYSTEM_NOTIFICATION(900)` | `handleSystemNotification` 展示 title/content，尊重 `silent`/`priority` |
| DTP-201 | P1 F | 收业务通知 `BUSINESS_NOTIFICATION(903)` | `handleBusinessNotification` 按 `eventType` 刷新对应本地列表（好友/群/设备）（已有 `businessNotification.spec.ts`） |
| DTP-202 | P1 F | 后台收新消息 | `showDesktopNotification`（权限先 `is_permission_granted`/`request_permission`） | 桌面通知弹出；点击发 `OPEN_CHAT` 跳会话 |
| DTP-203 | P2 D | 无权限/非桌面环境 | 通知插件未启用 | `nativeNotify` fail-open 静默降级，不抛错 |
| DTP-204 | P2 F | 免打扰会话 | 免打扰会话来消息 | 尊重会话 `UpdateChat` 免打扰设置，不弹通知 |

### 3.16 i18n 中英对齐 / 主题兼容

> 被测：`assets/i18n/{zh-CN,en-US}.json`、`assets/i18n/i18nKeys.spec.ts`、`i18n/index.ts`（根为 `messages`，key 不带 `messages.` 前缀）。

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| DTP-210 | P0 C | 运行 `i18nKeys.spec.ts` 检查① | zh-CN 与 en-US key 集合完全一致（无漏译） |
| DTP-211 | P0 C | 运行 `i18nKeys.spec.ts` 检查② | 代码中 `t()/$t()` 字面量 key 全部已定义（防界面显示原始 key 如 `chat.typing`） |
| DTP-212 | P1 X | 中/英切换 | 全部文案随 `locale` 切换，无硬编码中文（登录/气泡/设置/通知） |
| DTP-213 | P2 X | 深/浅色 | 弹窗/气泡/滑块/设置样式用主题变量，两主题均适配 |

---

## 4. 非功能（按客户端裁剪）

| ID | 优先级/类型 | 关注点 | 预期 / 门槛 |
|---|---|---|---|
| DTP-220 | P1 P | 消息队列吞吐 | `MessageQueue` 单会话窗口化线性 ~25 万/s（`MessageQueue.storm.spec.ts` 基线不回退） |
| DTP-221 | P1 P | 会话列表广播 | 真瓶颈：无窗口 O(M)find+O(MlogM)sort；10k 会话仅 ~1万更新/s（`client-stress.spec.ts` 记录，勿劣化） |
| DTP-222 | P1 C | 实时缓冲 | `RealtimeBuffer` 批量刷新不丢帧/不错位（`RealtimeBuffer.spec.ts`） |
| DTP-223 | P0 S | 多账号隔离 | DB/令牌/媒体缓存/store 四类隔离无泄漏（切号回归，见 3.11/3.8） |
| DTP-224 | P1 D | 断网恢复 | 拔网 30s→恢复：自动重连+离线补发+已读同步，消息不丢不重不乱序 |
| DTP-225 | P2 P | 内存 | 长会话滚动窗口化，`RepaintBoundary`；列表带 key（否则气泡状态错位） |
| DTP-226 | P2 X | 平台兼容 | macOS/Windows/Linux 窗控、截图、通知、全局快捷键差异化正确 |

---

## 5. 现有自动化基线 + 缺口

### 5.1 已有 vitest 规格（纳入回归，`npm run test:run`）

| 领域 | 规格文件 | 覆盖 | 适合 |
|---|---|---|---|
| ID 契约 | `utils/apiIds.spec.ts` | `parseApiId`/`normalizeApiIds` 科学计数/数组键 | 自动化（DTP-170~178） |
| JWT | `utils/jwt.spec.ts` | `parseJwtSub` 解析 | 自动化（DTP-024） |
| 历史游标 | `utils/historySync.spec.ts` | `nextHistoryCursor` 终止条件 | 自动化（DTP-055~059） |
| 撤回 | `utils/messageRecall.spec.ts` | 撤回窗口/权限逻辑 | 自动化（DTP-039~041） |
| 消息列表 | `utils/messageList.spec.ts` | 窗口化/去重/插入 | 自动化（DTP-030~038） |
| 预览文案 | `utils/messagePreview.spec.ts` | 会话最后一条预览三态 | 自动化（DTP-062） |
| 业务通知 | `utils/businessNotification.spec.ts` | 903 按 eventType 分发 | 自动化（DTP-201） |
| 连接路由 | `utils/connectRouting.spec.ts` | `loadWsEndpoints`/校验 | 自动化（DTP-140） |
| 群命令 | `utils/groupCommand.spec.ts` | `normalizeGroupBody`/成员解包 | 自动化（DTP-080~089） |
| 展示名 | `utils/displayName.spec.ts` | 名称回退链 | 自动化 |
| 头像 | `utils/avatar.spec.ts` | 头像回退 | 自动化 |
| 设备类型 | `utils/deviceType.spec.ts` | `resolveDeviceType` | 自动化 |
| 版本 | `utils/releaseVersion.spec.ts` | 版本比对 | 自动化 |
| 队列压测 | `utils/MessageQueue.spec.ts` / `.storm.spec.ts` / `RealtimeBuffer.spec.ts` / `client-stress.spec.ts` | 吞吐/背压/广播瓶颈 | 自动化（DTP-220~222） |
| Store | `store/modules/{chat,message,friends,group}.spec.ts` | Pinia 动作（AutoImport mock harness） | 自动化（DTP-030/060/070/083） |
| 通话 | `views/call/services/{callIdentity,callStateCursor,callTermination,meetRoom,rtc,videoQualityPolicy,audio/VoiceProcessor}.spec.ts` | 身份/状态游标/终止/房间/RTC/画质 | 自动化（DTP-120~131） |
| 常量 | `constants/CallType.spec.ts` | 码值 | 自动化（DTP-048/049） |
| 模型 | `models/{chatMessage,index}.spec.ts` | `normalizeMessage` 规范模型 | 自动化（DTP-050） |
| 输入/WS 请求 | `hooks/{useChatInput,useWsRequest}.spec.ts` | 输入编辑器 / requestId 追踪超时 | 自动化（DTP-036/150） |
| DB/同步 | `database/orm/core/DatabaseManager.spec.ts` / `database/sync/toEntity.spec.ts` | 本地库/实体映射 | 自动化 |
| 预览控件 | `views/preview/useImagePreviewControls.spec.ts` | 缩放/旋转 | 自动化（DTP-111） |
| i18n | `assets/i18n/i18nKeys.spec.ts` | 中英 key 一致 + 代码 key 已定义 | 自动化（DTP-210/211）— CI 必过 |
| 指令 | `directive/contextmenu/index.spec.ts` | 右键指令 | 自动化 |
| 类型门禁 | `vue-tsc --noEmit`（`type-check`/`build`） | 全量类型 | CI 必过 |

### 5.2 P0/P1 覆盖缺口与补测建议

- **登录二次验证（DTP-010~012）**：无 store/组件测试。建议补 `login/index.vue` 组件测试覆盖 `handleLoginChallenge` 与滑块签名 `signSliderCaptcha`（HMAC-SHA256 payload 拼装断言）。**手工回归重点**：真机异地/新设备触发。
- **401 单飞刷新（DTP-016/017）**：`api/index.ts` `refreshAccessToken` 单飞/重放无专测。建议补拦截器单测：并发 401 只刷新一次、refresh 失败发 `SESSION_EXPIRED`。
- **乐观发送失败态（DTP-034/035）**：`markSendFailed`/`resendMessage` 有 `messageList.spec` 间接覆盖但无「ACK 先到再 SEND_FAILED」时序专测。建议补 core `MESSAGE_HANDLERS` 时序单测。
- **切号数据隔离（DTP-021/163/164/223）**：`storage.setUser`/`mediaCache.init(userId)`/`sessionEpoch` 无端到端隔离测试。**手工回归必测**（A/B 草稿/emoji/缓存/config 不串号）。
- **WS 重连补发（DTP-142~144）**：Rust `conn.rs` 退避/心跳/half-open 无 JS 侧断言，Rust 侧需 `cargo test`/手工断网。**手工回归重点**：拔网恢复后 `REGISTER_SUCCESS` 触发一次离线补发。
- **续传（DTP-102~104）**：`resumableUpload` 无 spec。建议补 `check→缺片→merge` 纯逻辑单测（`PART_SIZE`/`undoneChunkMap`）。
- **多端已读同步（DTP-060/061）**：`handleApplyReadCursor` 无专测。建议补 chat store 未读非减法计算单测（防序号空洞虚高）。
- **通话乱序/陈旧帧（DTP-123/124）**：`callStateCursor.spec` 已覆盖 seq，建议补 `_shouldIgnoreFrame` 90s 陈旧丢弃断言。

### 5.3 自动化 vs 手工回归划分

- **强自动化**（纯逻辑/契约）：DTP-030~038、048~051、055~059、170~178、201、210~211、220~222 及 5.1 全部。
- **组件测试可自动化**：DTP-001~003、030、080、083、190~193。
- **必须手工/联调回归**（跨端/原生/时序）：DTP-010（二次验证）、021~022（切号隔离）、060~061（多端已读/离线重登）、120~132（通话状态机）、140~149（断网重连补发）、194~196（设备踢线/截图）、223~226（隔离/断网/平台）。

---

## 6. 追溯

| 需求域 | 用例区间 | 关键自动化 | 缺口 |
|---|---|---|---|
| 认证/登录/令牌/多账号 | DTP-001~025 | `jwt.spec`、（缺登录组件/401 单测） | 二次验证、401 单飞、切号隔离 |
| 会话与消息 | DTP-030~047 | `messageList.spec`/`messageRecall.spec`/`message.spec`/`useWsRequest.spec` | ACK/SEND_FAILED 时序 |
| 类型契约 | DTP-048~052 | `CallType.spec`/`chatMessage.spec` | — |
| 历史/游标/已读 | DTP-055~062 | `historySync.spec`/`chat.spec`/`messagePreview.spec` | 多端已读非减法 |
| 表情/贴纸/@ | DTP-063~068 | —（间接） | 贴纸批量、@mention 契约 |
| 联系人 | DTP-070~077 | `friends.spec`/`displayName.spec` | 备注边界 |
| 群组 | DTP-080~091 | `group.spec`/`groupCommand.spec` | 越权/审批流 |
| 媒体/缓存/续传 | DTP-100~112 | `useImagePreviewControls.spec` | 续传、缓存配额/隔离 |
| 通话 | DTP-120~132 | `call/services/*.spec`（7 份） | 陈旧帧、切语音 |
| 长连接 | DTP-140~151 | `connectRouting.spec`/`useWsRequest.spec` | Rust 重连/心跳（cargo/手工） |
| 初始化/隔离 | DTP-160~167 | —（间接 store） | sessionEpoch 端到端 |
| 雪花 ID | DTP-170~178 | `apiIds.spec` | WS 上行字符串化 |
| 搜索 | DTP-180~185 | —（Rust FTS） | 分词 isolate、切号 owner |
| 设置/截图/设备 | DTP-190~199 | —（组件） | 清空/清缓存/截图手工 |
| 通知 | DTP-200~204 | `businessNotification.spec` | 权限门控、免打扰 |
| i18n/主题 | DTP-210~213 | `i18nKeys.spec` | 主题兼容手工 |
| 非功能 | DTP-220~226 | `MessageQueue.storm.spec`/`client-stress.spec`/`RealtimeBuffer.spec` | 断网恢复、隔离 |
| 风控举报/申诉 | 见 `RISK-DTP-*` | `i18nKeys.spec` | 见 [`risk-domain/04-client-desktop.md`](../risk-domain/04-client-desktop.md) |

> 回填：本文档已纳入 [`README.md`](../README.md) 模块索引「桌面 lucky-client / DTP」。
