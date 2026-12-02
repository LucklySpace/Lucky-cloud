# 移动端 lucky-mobile 测试方案（短码 MOB）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md) 六节结构。用例编号 `MOB-<序号>`；优先级 P0–P3；类型：功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> 技术栈：Flutter + GetX（状态/路由/DI）+ dio + retrofit codegen + web_socket_channel + flutter_webrtc + floor(SQLite) + get_storage + flutter_secure_storage。
> 风控举报/申诉子域**不在本册重复**，只在 5.x/相关小节引用 [`risk-domain/05-client-mobile.md`](../risk-domain/05-client-mobile.md)。

---

## 1. 模块概览

- **职责**：lucky-cloud IM 的 iOS/Android 全功能客户端——登录鉴权、单/群会话与消息、联系人/群组、图片/语音/文件媒体、音视频通话、定位/地图、资料头像、本地持久化与多账号隔离。
- **关键组件（真实文件）**：
  - 路由：`lib/routes/app_routes.dart`（`Routes` 常量表）、`app_pages.dart`、`app_route_auth.dart`、`app_route_guest.dart`。
  - 控制器：`lib/app/controller/`——`login_controller.dart`、`user_controller.dart`、`chat_controller.dart`、`chat/chat_message_controller.dart`、`chat/chat_video_controller.dart`、`contact_controller.dart`、`device_controller.dart`、`home_controller.dart`、`search_controller.dart`、`sticker_controller.dart`、`wallet_controller.dart`。
  - 服务层：`lib/app/services/`——`websocket_service.dart`、`ws_request_registry.dart`、`message_store.dart`、`message_ordering.dart`、`message_recall.dart`、`message_normalizer.dart`、`message_search_index.dart`、`message_tokenizer.dart`、`business_notification.dart`、`upload_service.dart`、`download_service.dart`、`call_signaling_service.dart`、`livekit_call_service.dart`、`livekit_media_quality_policy.dart`、`notification_service.dart`、`push_notification_service.dart`、`client_config_store.dart`、`risk_actions.dart`、`session_id_resolver.dart`、`network_service.dart`、`group_operation_handler.dart`、`message_action_handler.dart`、`nfc_service.dart`、`event_bus_service.dart`。
  - API（retrofit）：`lib/app/api/`——`im_auth_api.dart`、`im_account_api.dart`、`im_chat_api.dart`、`im_message_api.dart`、`im_friend_api.dart`、`im_group_api.dart`、`im_file_api.dart`、`im_lbs_api.dart`、`im_device_api.dart`、`im_push_api.dart`、`im_sticker_api.dart`、`im_platform_api.dart`、`im_translation_api.dart`、`im_release_api.dart`、`im_ai_api.dart`、`im_wallet_api.dart`；工厂 `api_client_factory.dart` + `api_service.dart`。
  - 本地库：`lib/app/database/app_database.dart`（floor `@Database(version: 7)`，实体 `Chats`/`Friend`/`GroupMessage`/`SingleMessage`）+ `dao/`（`chats_dao`/`friend_dao`/`single_message_dao`/`group_message_dao`）。
  - 工具：`lib/utils/`——`http.dart`（dio 拦截器/401 刷新）、`user_scoped_storage.dart`、`session_id_cache.dart`、`api_signer.dart`、`rsa.dart`、`slider_captcha.dart`、`installation_identity.dart`、`audio.dart`、`webrtc.dart`、`websocket.dart`、`i18n_util.dart`、`validator.dart`、`api_response.dart`、`twemoji.dart`、`regex.dart`、`date.dart`、`file.dart`。
  - 常量：`lib/constants/app_message.dart`（`MessageType`/`MessageContentType` 枚举与线协议码）、`app_action_type.dart`、`group_operation_type.dart`。
- **上下游依赖**：im-gateway（WS + 多前缀 REST：`business`/`system`/`push`/`lbs`/`plat`）、im-auth、im-message、im-connect、im-business、im-oss、im-live、im-lbs、im-push。
- **对外契约**：WS 线协议码（`app_message.dart`）——`ackResp(301)`、`SEND_FAILED(304)`、`BUSINESS_NOTIFICATION(903)`、连接类 200–211（含 `approveJoinRequest(211)`）、消息类 1000–1006（`messageOperation(1006)`=撤回）、通话 `rtcCallState(710)`、`callRecord(600)`、消息内容类型 100/120/130/400–421/450–459/459(合并)/600。REST 返回统一 `Result` 信封（`result_envelope`），时间戳走 `ApiResponse.parseEpochMillis`（后端 Long→ToStringSerializer）。

## 2. 测试策略（本模块）

分层与既有基线对齐（`test/` 已有 26 个纯 Dart 测试文件、共 **214** 个 `test/testWidgets`）：

| 层级 | 范围 | 工具 | 现状 |
|---|---|---|---|
| 单元 Unit（纯逻辑） | 排序/撤回载荷/发送请求构造/搜索索引/分词/消息体多态/通话画质策略/契约路径/信封解析/签名/校验器 | `flutter test` | **已成体系**（214 例） |
| 契约 Contract | retrofit 路径前缀与 HTTP 方法、枚举与后端 `@JsonSubTypes` 逐码对齐、时间戳/雪花 ID 字符串 | `flutter test`（`retrofit_api_contract_test`、`message_body_test`） | 已有，需随后端演进维护 |
| 组件 Component（Widget） | 页面/气泡/输入框/列表窗口 | `flutter widget test` | **缺口大**（当前无 widget/集成测试目录） |
| 集成/E2E | 登录→WS→收发→ACK→离线补齐；上传/下载续传；通话信令 | 真机 + 后端全栈 | **手工为主** |
| 非功能 | 进会话时序/降采样/局部更新/多账号隔离/弱网降级/iOS-Android 一致 | 手工 + profile | 部分手工 |

**高风险区（P0 密集）**：401 单飞刷新+重放、多账号 `UserScopedStorage`/floor `ownerId` 隔离、乐观发送与失败重发、撤回 `toId` 推导、`User.==` 全字段相等（GetX Rx 通知坑）、`updateAvatar` 乐观写+失败回滚、OSS `identifier=内容 md5`、通话 `p2p 房间号不含参与者 userId`。

## 3. 功能用例（按子域分表）

### 3.1 认证 / 登录 / 令牌 / 多账号隔离

被测：`login_controller.dart`、`im_auth_api.dart`/`im_account_api.dart`、`http.dart`（401 拦截）、`user_scoped_storage.dart`、`session_id_cache.dart`、`app_database.dart`(floor `ownerId`)、`slider_captcha.dart`、`rsa.dart`、`installation_identity.dart`、`device_controller.dart`；路由 `Routes.LOGIN`/`LOGIN_AUTHORIZATION`/`SCAN`/`app_route_auth.dart`/`app_route_guest.dart`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-001 | P0 F | 未登录 | 手机号+密码登录 | `LoginController.handleLogin`(AuthType.password→authType='form')→`UserController.login`（`RSAService` 加密密码）；成功 `Get.offNamed(Routes.HOME)`；token 存 `flutter_secure_storage`；`LoginVo` 路由写 WS 端点 |
| MOB-002 | P0 F | 未登录 | 短信验证码登录（发码→输入） | `sendVerificationCode`→先滑块→`solveSliderCaptcha` 才发 SMS；`AuthType.verifyCode→authType='sms'`；60s 倒计时；验证码错误提示准确 |
| MOB-002a | P1 F | 新设备/异地登录 | 触发二次验证 | `login` 返回 `needVerify+verifyTicket`→`_handleLoginChallenge`（`NEW_REGION`/新设备）→绑定手机发码→`verifyLogin(ticket,code)`，ticket 发码不泄手机号 |
| MOB-003 | P1 F | 桌面/移动扫码授权 | 扫码 `Routes.SCAN`→`LOGIN_AUTHORIZATION` 确认 | 授权链路完成，另端登录成功 |
| MOB-004 | P1 F | 登录页 | 触发滑块验证 | `SliderCaptchaSigner` HMAC 与后端 `SliderCaptchaServiceImpl` 同口径；`SliderCaptchaTrack` 编码 `x,y,t;...`，末点补收尾点(`|lastX-distance|<=6`) |
| MOB-005 | P1 S | 登录页 | 密码字段传输 | 走 `RSAService`(rsa.dart) 加密公钥格式正确（PEM 头包裹） |
| MOB-006 | P0 B | 登录页 | 手机号/邮箱非法输入 | `Validator.validatePhone`/`validateEmail` 返回错误文案，不发请求 |
| MOB-007 | P0 F | 已登录、access token 过期 | 单请求触发 401 | `Http.onError` 单飞（`_refreshing ??= _runRefresh()`→`UserController.refreshAccessToken`，refresh 端点带 `skipAuth`+专用头）→置 `_retriedKey` 一次→`_replay` 原请求→用户无感 |
| MOB-008 | P0 C | access token 过期 | **并发**多请求同时 401 | 只发一次刷新（`_refreshing` 单飞 + `refreshAccessToken._refreshInFlight` 双层，覆盖 WS+HTTP 并发触发）；其余请求等同一 future 后重放 |
| MOB-009 | P0 N | refresh token 已被用过/失效 | 401→刷新失败 | `onAuthExpired`→`UserController.logout`，跳 `Routes.LOGIN`；`_retriedKey` 保证每请求只重放一次，不死循环 |
| MOB-010 | P1 B | 刷新进行中 | 刷新期间又来 401 | 复用在途 `_refreshing` future，`finally` 清空；不叠加第二次刷新（rotation 后 `_wsService.register(newToken)`） |
| MOB-011 | P0 S | 账号 A 已登录 | 切换/登录账号 B | `UserScopedStorage` 按 userId 分桶：`recent_emojis`/`search_history`/`SessionIdCache`(`session_id_cache.dart`) 不串号 |
| MOB-012 | P0 S | A、B 各有本地消息 | A 登录看会话/消息 | floor 行级 `ownerId` 过滤，只见 A 的数据；B 的消息不可见（`chats(ownerId,toId)` 索引） |
| MOB-013 | P1 N | 多账号切换 | 登出 A | 各控制器 `resetOnLogout`，A 的内存态清空；再登 B 不残留 A 草稿/emoji/sessionId |
| MOB-014 | P1 F | 设备管理 | 打开 `Routes.DEVICES` | `OnlineDevice.fromJson` 正确解析 `OnlineDeviceVo`；缺 `loginTime` 不崩、收敛 unknown key |
| MOB-015 | P1 S | 首次安装 | 观察安装标识 | `InstallationIdentity.value`（GetStorage 键 `device_fingerprint`）稳定，跨会话/登录不变、仅清数据/重装才变（`retrofit_api_contract_test` 已断言 Release API 用稳定安装标识） |
| MOB-016 | P2 B | 弱网 | 登录超时 | 兜底提示，不卡死 UI |
| MOB-017 | P2 X | 已登录 | 冷启动自动续期 | `UserController.hasPersistedSession` 时 `app_pages` 初始路由=`HOME`；`RouteAuthMiddleware`/`RouteGuestMiddleware` 据登录态重定向；无效 refresh 回 `Routes.LOGIN` |
| MOB-018 | P1 S | 登录响应 | 校验 WS 路由契约 | 缺主 WS 端点必须拒绝（`auth_routing_test` 已覆盖） |

### 3.2 会话与消息（收发 / 乐观发送 / 撤回 / @提及 / 语音 / 时序性能）

被测：`chat_controller.dart`、`chat/chat_message_controller.dart`、`user_controller.dart`（301/903/710 分发）、`websocket_service.dart`+`ws_request_registry.dart`（`WsRequestRegistry`）、`message_store.dart`、`message_ordering.dart`（`MessageOrdering`）、`message_recall.dart`（`MessageRecall.buildActionPayload`）、`message_status.dart`（`MessageSendStatus`）、`single_message.dart`/`group_message.dart`/`message_receive.dart`(`IMessage.buildRequest`)、`message_input.dart`(`_resolveMentionedUserIds`/`_mentionAll`)、`voice_recorder_button.dart`(录音)/`audio.dart`(播放)、`im_message_api.dart`(WS 为主路径，HTTP 兜底)/`im_chat_api.dart`；DB v7 含 `sendStatus`/`messageTempId`（默认 `sentCode`）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-050 | P0 F | 单聊会话 | 发文本 | `_buildPendingMessage` 乐观上屏(`MessageSendStatus.sending`，哨兵 `sequence=MessageOrdering.pendingSequenceFor`)；`_deliver` WS 上行 `requestId=messageTempId`；`WsRequestRegistry.track` 收 `ackResp(301)`→`sent`；WS-down/超时→`queued`（`chat_message_controller.dart`） |
| MOB-051 | P0 F | 群聊会话 | 发文本 | 同上，群路由带 `groupId` |
| MOB-052 | P0 N | 会话中 | 发送后收 `SEND_FAILED(304)`（敏感词/禁言/拉黑） | `markUpstreamFailed(requestId)`→`MessageSendStatus.failed`，**不自动重试**，UI 显失败态可手动重发（覆盖「先 301 sent 再 304 拒绝」的迟到失败；`_notifiedSendFailures` 去重） |
| MOB-053 | P0 F | 有失败消息 | 点 `resendMessage` | 早退若 `isSent`/`isSending`；**沿用原 tempId 与时间戳**（不当新消息），不产生重复条目（`message_send_test` 已覆盖） |
| MOB-054 | P0 B | 同一毫秒连发多条 | 快速连点 | 每条 `messageTempId` 唯一，不相撞 |
| MOB-055 | P1 B | 队列态区分 | 落库读回 | `queued`≠`failed`（编码不同）；只有 `queued` 会被自动冲刷；未知编码按「已发送」解释（`outbox_test`） |
| MOB-056 | P0 F | 自己发的单聊消息 | 长按→撤回 | `MessageRecall.buildActionPayload` 强制 `messageType=1006`（非原 1000/1001）+ `messageContentType=453`(recallMessage)；`toId` 取对端 |
| MOB-057 | P0 F | 收到的单聊消息 | 撤回（管理场景） | `toId` 取原发送者（不能是自己）（`message_recall_test`） |
| MOB-058 | P0 F | 群消息 | 撤回 | 带 `groupId`，不带 `toId`；消息体含被撤回 `messageId` 与操作人 |
| MOB-059 | P1 N | 路由字段缺失 | 撤回 | 回退当前会话补全；无法确定目标时**抛错**而非发必定 400 的请求 |
| MOB-060 | P0 F | 群聊 | @某成员发送 | `buildRequest` 带 `mentionedUserIds`（真的发出，非假列表）；单聊不带该字段 |
| MOB-061 | P1 F | 群聊 | @全体 | 携带全体标记；无提及时不带这两个字段（`message_send_test`） |
| MOB-062 | P1 F | 引用某条消息回复 | 发送 | 引用信息嵌入 `messageBody`（对齐 `ContentMessageBody`） |
| MOB-063 | P0 F | 会话内 | 录音发语音 | `voice_recorder_button.dart`(`package:record`，AAC-LC 16k 单声道 32k `.m4a`，min1s/max60s)→`sendAudioMessage`（乐观先上屏再 `UploadScene.audio`，此前为死代码）；`AudioMessageBody(120)` 带时长；播放走 `AudioPlayerUtil`(`audio.dart`) |
| MOB-064 | P1 N | 录音 | Android 未授 `RECORD_AUDIO` / 拖拽取消 | 引导授权不静默失败；上滑超 `cancelDragDistance` 取消发送；<1s 不发 |
| MOB-065 | P0 F | 排序 | 混合已定序+乐观消息 | 已定序按 `sequence`（非 messageTime）；乐观消息恒排在所有已定序之后；拿到服务端 `sequence` 后归位（`message_ordering_test`） |
| MOB-066 | P1 B | 排序哨兵 | 会话序号极大 | 哨兵不与服务端序号相撞、不溢出 int64；降序/升序严格互反 |
| MOB-067 | P0 F | 离线 A 发/B 重登 | 会话列表增量补齐 | 走全量会话同步 `syncFromServer(full:true)`/`refreshChatSessions`（修多端历史不同步：游标不再用 per-session `sequence`） |
| MOB-068 | P0 F | ACK 契约 | 上行后 | `WsRequestRegistry` 按 `requestId` 兑现等待；`ackResp(301)` 到达即 `sent` |
| MOB-069 | P1 F | 业务通知 | 收 `BUSINESS_NOTIFICATION(903)` | `resolveBusinessNotificationRoute` 按 eventType 前缀刷新对应本地列表（好友/联系人/群/设备）、无关事件不重拉会话列表（`business_notification_test`） |
| MOB-070 | P1 P | 进会话 | 打开会话页 | 时序：消息先于网络 `readChat`、先导航后加载、群成员非阻塞（修三段跳闪/点了没反应） |
| MOB-071 | P2 P | 长图片/头像列表 | 滚动 | `memCacheWidth` 降采样；日期正则 `static final`；Twemoji 预判；群成员 O(1) 查名 |
| MOB-072 | P1 P | 收到实时消息 | 会话列表更新 | 局部更新（非整表刷新）；`putAll` 批量原子（base 裸插 + FTS）；分词移 isolate |
| MOB-073 | P1 F | 消息落库即可搜 | 发/收后搜索 | `message_store.put` 消息与索引同进；改写内容旧词搜不到新词搜得到；无 `messageId` 跳过 |
| MOB-074 | P2 B | 删除/撤回 | 删一条 | 基表与 FTS 索引同退，不留残（`message_store_test`） |
| MOB-075 | P1 F | 消息体多态 | 收各类型 | 130→`StickerMessageBody`(读 url)、600→`CallRecordMessageBody`、459→`MergeMessageBody`、100→`ImageMessageBody`(读 path)、120→`AudioMessageBody`(带时长)（`message_body_test`，逐码对齐后端 `@JsonSubTypes`） |
| MOB-076 | P1 N | WS 断线 | 拔网重连 | `WebSocketService`(`websocket_service.dart`，非旧 `WebSocketUtility`) 指数退避重连(cap 60s)+心跳(`heartBeatPing 206`)；`registerSuccess(209)`→`replayOfflineMessages()`+`flushOutbox()`；重连即 `fetchMessages()` 补齐；不丢不重（应用层 ack+去重） |
| MOB-077 | P2 B | 雪花 ID | 大 Long ID 出入站 | ID 全程字符串，出站收口，不被 SQLite REAL 变科学计数法致后端 400 |

### 3.3 联系人 / 好友 / 群组

被测：`contact_controller.dart`(`sendFriendRequest`/`handleFriendApprove(approveStatus 1|2)`/`deleteFriend`/`updateFriendRemark`/`blockFriend`/`unblockFriend`/`searchUser`/`fetchGroups`)、`im_friend_api.dart`(`/api/v1/relationship/*`)、`friend.dart`/`friend_request.dart`/`blacklist.dart`；群管理逻辑在 `chat/chat_group_controller.dart`(`createGroup`/`inviteMembers`/`kickMember`/`setAdmin`/`transferOwner`/`quitGroup`/`dismissGroup`)、`im_group_api.dart`、`group.dart`/`group_member.dart`/`group_invite_request.dart`；路由 `CONTACTS`/`ADD_FRIEND`/`FRIEND_REQUESTS`/`FRIEND_PROFILE`/`FRIEND_SETTINGS`/`GROUPS_LIST`/`CREATE_GROUP`/`GROUP_CHAT_INFO`/`INVITE_GROUP_MEMBERS`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-120 | P0 F | 联系人页 | 搜索并加好友 | 走 `im_friend_api` 发起申请；对端收 903 好友申请通知刷新列表 |
| MOB-121 | P0 F | 有好友申请 | 同意/拒绝 | 关系更新；`friend.relation.*`(903) 触发联系人列表刷新 |
| MOB-122 | P1 F | 好友资料页 | 删除好友 | 关系解除；本地 `FriendDao` 同步；会话列表联动 |
| MOB-123 | P1 F | 好友设置 | 拉黑/取消拉黑 | `blacklist` 更新；`friend.blacklist`(903，非 relation 前缀也命中)刷联系人 |
| MOB-124 | P1 F | 好友设置 | 改备注 | `friend.remark` 刷新联系人**且**重拉会话列表（标题变化） |
| MOB-125 | P1 F | 显示名回退 | 备注/昵称混合 | `Friend.displayName` 备注>昵称，空串继续回退，不显示空白（`display_name_test`） |
| MOB-126 | P0 F | 群列表 | 创建群、选成员 | `im_group_api` 建群成功，进群会话 |
| MOB-127 | P0 F | 群资料页 | 邀请成员 | `group_invite_request`；`approveJoinRequest(211)` 审批入群链路正确 |
| MOB-128 | P1 F | 群成员显示名 | 混合备注/群昵称/昵称 | `GroupMember.displayName` 好友备注>群昵称>用户昵称，空串继续回退（`display_name_test`） |
| MOB-129 | P1 F | 群备注改名 | 改群名 | `group.remark.updated`(903) 只刷群列表、**不**触发成员刷新 |
| MOB-130 | P2 B | 空/大群 | 打开 200+ 成员群 | 成员列表非阻塞加载，名称 O(1) 命中 |
| MOB-131 | P2 N | 越权操作 | 非管理员改群设置 | UI 屏蔽/后端拒绝，提示准确 |

### 3.4 媒体（图片 / 语音 / 文件 上传下载 / 续传）

被测：`im_file_api.dart`、`upload_service.dart`(`UploadService`：`computeIdentifier`/`UploadScene{image,avatar,audio,file}`；`_partSize=8MiB`/`_maxConcurrency=2`/`_maxPartRetry=3`)、`download_service.dart`(`DownloadService.download`)、`upload.dart`、`file.dart`；气泡 `file_bubble.dart`。契约：仅 `UploadScene.file` 且 >阈值走分片 check→init/undoneChunkMap→预签名 PUT 直传 S3(`_putPartWithRetry` 裸 PUT 无鉴权)→merge(POST)；OSS `identifier=内容 md5`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-160 | P0 F | 会话内 | 发小图片 | 单发 FormData 到场景端点；`computeIdentifier` = 文件**内容 md5**（否则会发错文件）；消息体读 `path` |
| MOB-161 | P0 F | 大文件(>8MiB) | 分片上传 | `checkMultipart`→`isNew` `initMultipart` 得预签名 `uploadUrl` map→并发(2)分片 PUT→`mergeMultipart`；`_partSize` 固定常量（无状态续传） |
| MOB-162 | P0 F | 上传中断 | 杀进程后重发同文件 | `checkMultipart` 回 `undoneChunkMap`，只补 undone 分片，不从头传（断点续传） |
| MOB-163 | P1 B | 秒传 | 发已存在文件 | `checkMultipart.isFinish==1` 秒返已存在 `path`，不重复上传 |
| MOB-164 | P0 F | 收到文件消息 | 下载 | `DownloadService.download` 写 `.part`，`Range: bytes=n-`；`validateStatus` 接受 200/206/416；完成 `rename` 为最终名；`file_bubble` 接入 + 失败回退 `_launchExternal` |
| MOB-165 | P0 F | 下载中断 | 断网后续下 | 依 `.part` 已下字节发 `Range` 续传；206 追加/200 覆盖/416+已存在→视为已完成 rename，不重下 |
| MOB-166 | P1 N | 校验失败 | 下载完成后校验 | md5/大小不符时重下或报错，不静默污染缓存 |
| MOB-167 | P1 F | 语音 MIME | 发 AAC-in-MP4 语音 | 后端按音频场景归一化 `video/mp4→audio/mp4`（移动端走音频端点，不再 501500） |
| MOB-168 | P2 B | 超大文件 | 超限上传 | 前端限制/提示，不发起 |
| MOB-169 | P2 D | 弱网 | 上传/下载抖动 | 分片重试与超时兜底，进度不倒退致错 |

### 3.5 音视频通话（/live 信令 / p2p 房间 / WHIP-WHEP / LiveKit）

被测：`chat/chat_video_controller.dart`（`initiateCall`/`acceptCall`/`rejectCall`/`cancelCall`/`hangupCall`/`handleCallState`）、`call_signaling_service.dart`（`/live` WS，token 走 query 参数；`join`/`leave`/`sendSignal`+15s 心跳）、`livekit_call_service.dart`、`livekit_media_quality_policy.dart`(`CallVideoQualityPolicy`)、`call_session.dart`(`CallSignal`/`MediaSession`/`CallStateFrame`/`newP2PRoomId`)、`user_controller.dart`(710 镜像)；路由 `VIDEO_CALL`。信令走 IM 主 WS 信封 `videoMessage(1002)`，`CallType` 700–712（`rtcRinging 709`/`rtcCallState 710`）；媒体仅 LiveKit（旧 `utils/webrtc.dart` SRS WHIP/WHEP 已整段注释、不生效）；对齐 im-live 权威状态机。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-190 | P0 F | 单聊 | 发起视频通话 | `newP2PRoomId` 生成 `call-p2p-<video\|voice>-<uuid>`；`initiateCall` 经 `videoMessage(1002)` 发 `rtcStartVideoCall(701)`；结束落 `CALL_RECORD(600)` |
| MOB-191 | P0 S | 通话房间号 | 观察房间号 | **不含参与者 userId**（第三方不可反推）；每次唯一（`call_session_test`） |
| MOB-192 | P0 F | 被叫端 | 收到来电信令 | INVITING/RINGING 唤起来电 UI 并回执 `rtcRinging(709)`；接听/挂断经 `call_signaling_service`；`CallSignal.fromJson` 解析 join 广播含成员花名册 |
| MOB-193 | P0 F | 接通 | LiveKit 媒体建立 | `MediaSession.fromJson` `provider=livekit`→`isLiveKit`，`livekit_call_service.connect` 带连接参数；未知 provider 不静默失败而如实报错（`outbox_test`/`call_session_test`） |
| MOB-194 | P0 F | 权威状态 | 服务端下发 `rtcCallState(710)` | `user_controller` 单独镜像（不走旧 relay），以服务端为准（`callId`/`seq` 防乱序） |
| MOB-195 | P1 P | 通话中 | 网络波动 | `CallVideoQualityPolicy` 默认 1080p 起步；连续 poor 达阈值逐档降 high→medium→low；连续 stable 逐档升；unknown 不切换（`call_video_quality_policy_test`） |
| MOB-196 | P1 N | 被叫忙/拒接 | 对端拒绝 | 状态收敛为已挂断/未接，落通话记录 |
| MOB-197 | P1 N | 通话被风控拦截 | im-live `CallStartRiskGuard` 拒绝 | 信令 `CODE_REJECTED`→SEND_FAILED，UI 提示（引用 risk-domain，本册不展开） |
| MOB-198 | P2 X | iOS/Android | 权限（麦克风/摄像头） | 首次请求权限，拒绝后不崩、可再次引导 |
| MOB-199 | P2 B | 多实例后端 | 亲和/外置校验 | 同一 callId 路由到同实例（对齐 im-live 说明；手工） |

### 3.6 定位 / 地图

被测：`location_picker_page.dart`/`location_share_page.dart`/`location_viewer_page.dart`(`lib/app/ui/pages/map/`)、`message_input.dart`(`_pickAndSendLocation`/`_startLocationShare`)、`chat_message_controller.dart`(`sendLocationMessage`/`sendLocationShareSignal`)、`im_lbs_api.dart`；路由 `NEARBY_PEOPLE`。**移动端全量发起**（发送位置，桌面端只收不发）；地图渲染 `flutter_map`+OSM 瓦片，外链导航深链高德；实时共享走 im-lbs Redis 房间（坐标不落消息库）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-220 | P0 F | 会话内 | 选点发送位置消息 | `_pickAndSendLocation`→`sendLocationMessage`，内容类型 `location(300)` + `LocationMessageBody`；气泡+大图展示，外链高德导航 |
| MOB-221 | P0 F | 实时共享 | 开始共享位置 | 先发 `locationShare(301)` 信号(`LocationShareMessageBody{sessionId,status,operatorId}`)；`location_share_page` `Timer.periodic(3s)` 调 `lbsShareUpdate`(有定位)/`lbsShareMembers`(旁观) 三端同步；`dispose`→`lbsShareLeave`；15s 不报后端清房间 |
| MOB-222 | P1 F | 附近的人 | `NEARBY_PEOPLE` | `im_lbs_api` 附近查询坐标字段与网关 `/lbs` 前缀一致（`retrofit_api_contract_test`） |
| MOB-223 | P1 D | 地图 provider | 高德不可用 | 渲染回退（OSM 瓦片免 key，数据经后端）；key 不下发客户端 |
| MOB-224 | P1 N | 定位权限 | 拒绝定位 | 引导授权，未授权不静默上报空坐标 |
| MOB-225 | P2 X | iOS ATS | 瓦片/静态图 https | CSP/ATS 允许 https 图源，图片正常显示 |
| MOB-226 | P2 B | 共享退出 | 杀进程/切后台 | 后端房间过期清理，不残留共享态 |

### 3.7 资料 / 头像更新链路

被测：`user_profile_page.dart`(`lib/app/ui/pages/my/`)、`lib/app/ui/pages/setting/*`、`user_controller.dart`（`updateAvatar`/`uploadImage`/`updateUserInfo`/`getUserInfo`/`pendingAvatar`=`Rxn<File>`）、`user.dart`（`User.operator ==`/`hashCode`）、`upload_service.dart`(`UploadScene.avatar`)。回归重点：`User.==` 全字段值相等（GetX Rx 通知坑）、`updateAvatar` 乐观写 + 失败回滚。
> **NSFW 说明**：移动端**无客户端审核门控**——头像上传直接走 `UploadScene.avatar`，不做本地 NSFW 判定；内容审核与「服务不可达 fail-open」是后端 im-oss 职责（见 [`backend/im-oss.md`](../backend/im-oss.md)）。本节只验客户端行为，不重复后端 fail-open 用例。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-240 | P0 F | 我的资料页 | 改昵称/签名并保存 | `updateUserInfo`→`userInfo.value` 单一权威更新，UI **即时**刷新（不需重启） |
| MOB-241 | P0 F | 头像上传 | 选图(相机/相册)→裁剪→上传→保存 | `pendingAvatar.value` 本地即时预览；`uploadImage`(`UploadScene.avatar`) 得 URL；`updateAvatar` 提交**完整 profile**（`gender` 后端 `@NotNull`，缺字段会 400）后 `userInfo` 落最终 URL |
| MOB-242 | P0 F（回归） | 改任意资料字段 | 保存后观察列表/气泡处头像与昵称 | **`User.==` 比全字段值相等**（非仅 userId），GetX Rx 相等判定不跳过通知，`avatar`/`name`/`selfSignature` 单独变化也触发 Obx 重建，改后立即生效（此前需重启才生效的真凶） |
| MOB-243 | P0 N | 上传失败 | 上传中服务返回错误/超时 | `updateAvatar` **回滚** `userInfo.value = current`，`pendingAvatar` 清除，不留半更新态 |
| MOB-244 | P1 N | 后端审核不通过 | 上传违规图（后端拒） | 提示后端消息，不落最终头像；客户端不做本地判定（审核在后端） |
| MOB-245 | P2 D | NSFW 服务不可达（后端 fail-open） | 上传合规图但审核服务宕机 | 头像**正常更新**（后端 fail-open，客户端无感）——本例为跨端联调点，客户端只断言不被误阻断 |

### 3.8 列表性能 / 质量

被测：会话/消息/成员列表构建、`message_window_test`（窗口化+分页 offset）、气泡组件（`AudioBubble` 等）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-260 | P0 F | 消息列表含语音气泡 | 快速滚动/增删 | 列表项**必带 key**，否则 `AudioBubble` 播放态错位（回归项） |
| MOB-261 | P0 B | 窗口化 | 超上限后新消息进 | 裁掉最旧、保留最新 N 条**连续前缀**（offset 由列表长度推导的前提） |
| MOB-262 | P0 F | 被裁消息 | 向上翻页 | 按 `offset=列表长度` 读回被裁消息，不重复、不漏（realtime 插入与分页撞同条也不重复，`message_window_test`） |
| MOB-263 | P1 P | 重绘隔离 | 局部更新一条 | `RepaintBoundary` 隔离，不整列重绘；`RxList` 不重复 `refresh` |
| MOB-264 | P2 B | 主题切换 | 切深/浅色 | 不出现 `static final` 读 themed 值锁死主题 |
| MOB-265 | P2 X | 滚动物理 | iOS/Android | 不硬编码 `BouncingScrollPhysics`，各平台默认物理 |

### 3.9 设备级偏好 / 通知 / 钱包入口

被测：`user_scoped_storage.dart`、`notification_service.dart`(`LocalNotificationService`，全局键 `cacheKeyNotificationEnable/ShowPreview/Sound/Vibrate`)/`push_notification_service.dart`(`PushNotificationService`，FCM 未配置降级 no-op)/`im_push_api.dart`、`language_setting_page.dart`(全局键 `app_locale`)、`wallet_controller.dart`/`AppConfig.walletEnabled`/`Routes.WALLET`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-280 | P1 F | 多账号 | 切 A→B 看语言/通知设置 | 语言(`app_locale`)/通知开关等**设备级偏好全局共享**（裸 `GetStorage`，有意不分桶），跨账号一致 |
| MOB-281 | P0 S | 多账号 | 切 A→B 看 emoji/搜索历史/sessionId/clientConfig/缓存 profile | **用户级分桶**（`UserScopedStorage` 键 `u:{uid}:{key}`），不串号（与 MOB-011 同源） |
| MOB-282 | P1 F | 收到离线消息 | 后台推送 | `push_notification_service` 展示通知；`im_push_api` 用独立网关 `/push` 前缀与正确 HTTP 方法（`retrofit_api_contract_test`） |
| MOB-283 | P1 F | 点击通知 | 从通知进会话 | 正确路由到对应会话，不错乱 owner |
| MOB-284 | P1 F | 钱包入口 | 观察「我的」入口 | `AppConfig.walletEnabled=false`（im-wallet 服务不存在），`my_page.dart` `if(walletEnabled)` 隐藏入口；`app_bindings` 不注册 `WalletController` |
| MOB-285 | P2 N | 强开钱包路由 | 直达 `Routes.WALLET` | 优雅拦截/占位，不崩（`WalletController` 未绑定时不应 `Get.find` 失败） |

### 3.10 契约对齐后端

被测：`retrofit_api_contract_test`、`message_body_test`、`result_envelope_test`、`api_response_time_test`、`release_info_test`；`client_config_store.dart`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-310 | P0 C | 网关前缀 | 各 API 路径 | 好友/群/设备/会话走 `business`；push 走 `push`；LBS 走 `lbs`；OCR 走 `plat`；Release 走 `system`；account/AI/翻译不回退手写路径（`retrofit_api_contract_test`） |
| MOB-311 | P0 F | 会话/历史 | 拉会话列表/历史 | 会话带 `ownerId`；历史消息带 `userId`；撤回类型 `1006` 三处口径一致（对齐后端，避免 400） |
| MOB-312 | P0 F | 离线 ACK | 离线消息重连后 | 走离线 ACK 补齐，游标推进正确 |
| MOB-313 | P1 F | 贴纸体 | 收贴纸消息 130 | body 为 `{id,url,name}`；读 `url` 而非 path（`sticker.dart`/`message_body_test`） |
| MOB-314 | P1 B | 时间戳 | Long 字符串 / 数字 / 缺失 | `ApiResponse.parseEpochMillis` 数字/数字串均解析、结果不随本机时区变；ISO 串不再被解析（让问题显形）；空/非法回退默认（`api_response_time_test`） |
| MOB-315 | P1 B | 信封 | `Result.fromJson` | timestamp 字符串/数字均可；缺失回退当前时间不抛；业务失败码原样保留；data 解析抛错降级为失败 Result 不崩（`result_envelope_test`） |
| MOB-316 | P1 F | 认证契约 | refresh 调用 | 保留 refresh token 专用头与 `skipAuth` 语义（`retrofit_api_contract_test`） |
| MOB-317 | P1 X | Release | 查最新版本 | `ReleaseInfo` 兼容 Long 字符串，完整解析更新策略与资产（`release_info_test`） |
| MOB-318 | P0 X | iOS ATS | https-only 资源 | Info.plist ATS 配置齐（曾缺）——图片/瓦片/媒体可加载 |
| MOB-319 | P0 X | Android 权限 | 录音/相机/定位 | Manifest 含 `RECORD_AUDIO` 等（曾缺），运行时请求正常 |
| MOB-320 | P1 F | clientConfig | 登录下发开关 | `client_config_store`(`ClientConfigStore`) 随 `LoginVo.clientConfig` 载入；键缺失默认与后端口径一致 |

### 3.11 i18n 中英对齐 / iOS-Android 一致性

被测：`i18n/app_trans.dart`(`AppTranslations`)、`i18n/zh_CN.dart`(`zhCN`)/`i18n/en_US.dart`(`enUS`) 扁平点号键 map、`i18n_util.dart`(`I18n.t`/`.has`)、`i18n_parity_test`、`twemoji.dart`。缺键回退 `fallbackLocale`(en_US)→裸键串。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| MOB-340 | P0 F | i18n | key 集合对齐 | zh_CN 与 en_US key 集合一致（无漏译）（`i18n_parity_test`） |
| MOB-341 | P0 F | i18n | 代码 `.tr` 用到的 key | 全部已定义，无硬编码中文（`i18n_parity_test`） |
| MOB-342 | P1 X | 语言切换 | 中↔英切换 | 全部文案随语言切换，无残留 |
| MOB-343 | P1 X | emoji 跨平台 | 各系统显示 emoji | `twemoji` 图片化，避免 iOS/Android 字体差异；码点算法正确 |
| MOB-344 | P2 X | 交互一致 | long-press / bottomSheet / 滚动 | iOS 与 Android 行为一致，无平台专有崩溃 |
| MOB-345 | P2 X | 设备类型/分组 i18n | 设备页 | 设备类型/分组→key（大小写不敏感）（`online_device_test`） |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| MOB-400 | P1 P | 进会话渲染时序 | 消息先于网络、先导航后加载、群成员非阻塞——无跳闪、点击即响应（3.2 MOB-070 专项） |
| MOB-401 | P1 P | 列表滚动 | 图片 `memCacheWidth` 降采样、`RepaintBoundary`、局部更新，大列表 60fps 不掉帧 |
| MOB-402 | P0 C | 并发 401 刷新 | 单飞不重复（MOB-008） |
| MOB-403 | P0 S | 多账号数据隔离 | floor `ownerId` + `UserScopedStorage` 双层不串号（MOB-011/012/281） |
| MOB-404 | P1 D | 弱网/断线降级 | WS 重连、上传下载续传、通话降码、地图回退，均有兜底不崩 |
| MOB-405 | P2 P | 冷启动 | 自动续登 + 首屏会话列表加载时间在预算内 |
| MOB-406 | P1 S | 敏感数据存储 | token 存 `flutter_secure_storage`；日志不打印明文 token/手机号 |

## 5. 现有自动化基线 + 缺口

### 5.1 已有测试（`lucky-mobile/test/`，26 文件 / **214** 例，纯 Dart 单元/契约，`flutter test` 全绿为门禁）

| 文件 | 例数 | 覆盖（对应用例） |
|---|---|---|
| `message_search_index_test.dart` | 24 | 按会话聚合搜索、跨会话倒序、owner 隔离（MOB-073/012） |
| `validator_test.dart` | 19 | 手机号/邮箱校验（MOB-006） |
| `business_notification_test.dart` | 15 | 903 路由刷新（MOB-069/124/129） |
| `message_tokenizer_test.dart` | 13 | 分词/查询表达式（MOB-073） |
| `message_send_test.dart` | 12 | @提及/@全体/引用/重发沿用 tempId（MOB-053/060/061/062） |
| `message_ordering_test.dart` | 12 | 定序/乐观哨兵/归位（MOB-065/066） |
| `call_session_test.dart` | 12 | p2p 房间号、MediaSession、CallSignal（MOB-190/191/192/193） |
| `retrofit_api_contract_test.dart` | 10 | 网关前缀/HTTP 方法/refresh 头（MOB-310/316/282/222） |
| `message_store_test.dart` | 10 | 落库与索引同进同退（MOB-073/074） |
| `online_device_test.dart` | 9 | 设备解析 + i18n key（MOB-014/345） |
| `highlighted_text_test.dart` | 9 | 高亮与分词同口径（搜索） |
| `message_recall_test.dart` | 8 | 1006 撤回载荷/toId 推导（MOB-056/057/058/059） |
| `call_video_quality_policy_test.dart` | 8 | 画质逐档升降（MOB-195） |
| `slider_captcha_test.dart` | 7 | 滑块签名/轨迹（MOB-004） |
| `display_name_test.dart` | 7 | 显示名回退（MOB-125/128） |
| `search_backfill_test.dart` | 6 | 索引回填幂等/脏数据跳过 |
| `outbox_test.dart` | 6 | queued vs failed / MediaSession（MOB-052/055/193） |
| `message_window_test.dart` | 6 | 窗口化+分页 offset 自洽（MOB-261/262） |
| `result_envelope_test.dart` | 5 | Result 信封解析（MOB-315） |
| `message_body_test.dart` | 5 | 消息体多态逐码（MOB-075/313） |
| `api_response_time_test.dart` | 5 | epochMillis 解析（MOB-314） |
| `i18n_parity_test.dart` | 2 | 中英 key 对齐 + `.tr` 已定义（MOB-340/341） |
| `auth_routing_test.dart` | 2 | 登录响应 WS 路由契约（MOB-018） |
| `rsa_test.dart` | 1 | 公钥 PEM 格式（MOB-005） |
| `release_info_test.dart` | 1 | Release 兼容 Long（MOB-317） |

门禁：`flutter analyze`（无 error）+ `flutter test`（214 例）。

### 5.2 缺口（P0/P1 优先补测）

- **组件/集成层几乎为空**：无 `integration_test/`、无 widget test。页面（登录/会话/资料/通话/地图）无 UI 断言。
- **P0 缺口（建议优先补单元/组件测）**：
  - 401 单飞刷新+重放与并发去重（MOB-007/008/009/010）——可对 `http.dart` 拦截器做单元测（mock dio）。
  - 多账号 `UserScopedStorage` 分桶 + floor `ownerId` 隔离（MOB-011/012/281）——可对 `user_scoped_storage.dart` + DAO 做单元/DB 测。
  - `User.==` 全字段相等回归（MOB-242）——`user.dart` `operator ==`/`hashCode` 纯单元测，防 GetX Rx 通知坑复发。
  - 上传/下载续传（MOB-161/162/164/165）与 OSS `identifier=内容 md5`（MOB-160）——对 `upload_service`/`download_service` 的分片/Range 逻辑做单元测。
  - 头像 `updateAvatar` 失败回滚（MOB-243）——`user_controller` 上传失败时 `userInfo.value=current` 回滚的单元测；NSFW/fail-open 本身是后端 im-oss 用例，移动端只联调不重复。
- **P1 缺口**：WS 重连/心跳/ack 去重（MOB-076）、进会话时序（MOB-070/400）、地图实时共享房间轮询（MOB-221）、通话信令端到端（MOB-192/194）——多为手工回归，建议至少对 `WsRequestRegistry`、`call_signaling_service` 纯逻辑补单元测。
- **自动化 vs 手工划分**：
  - **自动化（`flutter test`）**：3.2/3.10/3.11 的纯逻辑（排序/撤回/发送构造/信封/契约/i18n）已自动化；建议新增上列 P0 单元测。
  - **手工回归**：登录多方式、扫码授权、真机上传下载续传、真机通话（WHIP/WHEP/LiveKit）、地图定位与实时共享、iOS/Android 一致性、通知点击路由、头像即时刷新（MOB-242 视觉验证）。

## 6. 追溯

| 需求域 | 关键用例 | 自动化 |
|---|---|---|
| 认证/令牌/多账号隔离 | MOB-001..018, 403 | 部分（`auth_routing`/`slider_captcha`/`rsa`/`validator`）；401 刷新与隔离**待补** |
| 会话与消息 | MOB-050..077, 400 | 强（`message_ordering`/`_send`/`_recall`/`_store`/`_window`/`_body`/`outbox`/`business_notification`） |
| 联系人/好友/群组 | MOB-120..131 | 部分（`display_name`/`business_notification`）；关系写路径手工 |
| 媒体上传下载/续传 | MOB-160..169 | **待补**（`upload_service`/`download_service` 单元） |
| 音视频通话 | MOB-190..199 | 中（`call_session`/`call_video_quality_policy`）；信令 e2e 手工 |
| 定位/地图 | MOB-220..226 | 契约部分（`retrofit_api_contract`）；发起/实时共享手工 |
| 资料/头像（User.== 坑） | MOB-240..245 | **待补**（`user.dart ==` 单元 + 头像 fail-open） |
| 列表性能/质量 | MOB-260..265, 401 | `message_window`；渲染/key 手工+profile |
| 偏好/通知/钱包 | MOB-280..285 | `retrofit_api_contract`(push)；分桶待补 |
| 契约对齐后端 | MOB-310..320 | 强（`retrofit_api_contract`/`result_envelope`/`api_response_time`/`message_body`/`release_info`） |
| i18n/平台一致 | MOB-340..345 | `i18n_parity`/`online_device`；交互一致手工 |
| **风控 举报/申诉** | 见 [`risk-domain/05-client-mobile.md`](../risk-domain/05-client-mobile.md)（`RISK-MOB-001..052`） | 本册**不重复**，仅在 MOB-197 等处引用 |

> 风控接入（举报入口/账号限制申诉/`ClientConfigStore` 开关显隐/`RiskActions`/`RiskPunishment` 模型/`punishment_page`）完整设计与用例见 `risk-domain/05-client-mobile.md`；本册通话拦截（MOB-197）等仅作场景引用。
