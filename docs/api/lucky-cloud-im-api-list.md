# Lucky Cloud IM API Export

Generated from backend Controller annotations. Import `lucky-cloud-im-postman-collection.json` into Postman or Apipost, then import `lucky-cloud-local.postman_environment.json` as the environment.

| Module | Count |
| --- | ---: |
| auth | 14 |
| business | 42 |
| message | 8 |
| leaf | 2 |
| oss | 13 |
| database | 100 |

## Endpoints

### auth

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| POST | `/auth/api/{{version}}/auth/login` | AuthController | 统一登录 |
| GET | `/auth/api/{{version}}/auth/qrcode` | AuthController | 生成认证二维码 |
| POST | `/auth/api/{{version}}/auth/qrcode/scan` | AuthController | 二维码扫码授权 |
| GET | `/auth/api/{{version}}/auth/qrcode/status` | AuthController | 轮询二维码状态 |
| GET | `/auth/api/{{version}}/auth/info` | AuthController | 获取用户信息 |
| GET | `/auth/api/{{version}}/auth/sms` | AuthController | 发送登录验证码 |
| GET | `/auth/api/{{version}}/auth/publickey` | AuthController | 获取 RSA 公钥 |
| GET | `/auth/api/{{version}}/auth/refresh/token` | AuthController | 刷新访问令牌 |
| GET | `/auth/api/{{version}}/auth/online` | AuthController | 在线状态查询 |
| GET | `/auth/api/{{version}}/auth/logout` | AuthController | 退出登录 |
| PUT | `/auth/api/{{version}}/auth/password` | AuthController | 修改密码 |
| POST | `/auth/api/{{version}}/auth/password` | AuthController | 密码加密（调试用） |
| GET | `/auth/api/{{version}}/oauth2/authorize` | OAuth2Controller | 授权码请求 |
| POST | `/auth/api/{{version}}/oauth2/token` | OAuth2Controller | 换取访问令牌 |

### business

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| POST | `/business/api/{{version}}/user/list` | UserController | 查询用户列表 |
| GET | `/business/api/{{version}}/user/one` | UserController | 查询用户信息 |
| POST | `/business/api/{{version}}/user/create` | UserController | 创建用户 |
| POST | `/business/api/{{version}}/user/update` | UserController | 更新用户 |
| DELETE | `/business/api/{{version}}/user/delete` | UserController | 删除用户 |
| POST | `/business/api/{{version}}/group/create` | GroupController | 创建群聊 |
| POST | `/business/api/{{version}}/group/invite` | GroupController | 邀请群成员 |
| POST | `/business/api/{{version}}/group/member` | GroupController | 查询群成员 |
| POST | `/business/api/{{version}}/group/approve` | GroupController | 审批群邀请 |
| POST | `/business/api/{{version}}/group/invite/list` | GroupController | 群申请列表 |
| POST | `/business/api/{{version}}/group/info` | GroupController | 查询群信息 |
| POST | `/business/api/{{version}}/group/update` | GroupController | 修改群信息 |
| POST | `/business/api/{{version}}/group/quit` | GroupController | 退出群聊 |
| POST | `/business/api/{{version}}/group/member/update` | GroupController | 修改群成员信息 |
| POST | `/business/api/{{version}}/group/member/kick` | GroupController | 踢出群成员 |
| POST | `/business/api/{{version}}/group/member/setAdmin` | GroupController | 设置/取消管理员 |
| POST | `/business/api/{{version}}/group/transferOwner` | GroupController | 移交群主 |
| POST | `/business/api/{{version}}/group/setJoinMode` | GroupController | 设置群加入方式 |
| POST | `/business/api/{{version}}/group/member/mute` | GroupController | 禁言/取消禁言成员 |
| POST | `/business/api/{{version}}/group/muteAll` | GroupController | 全员禁言/取消全员禁言 |
| POST | `/business/api/{{version}}/group/dismiss` | GroupController | 解散群组 |
| POST | `/business/api/{{version}}/group/announcement` | GroupController | 设置群公告 |
| GET | `/business/api/{{version}}/relationship/contacts/list` | RelationshipController | 查询好友列表 |
| GET | `/business/api/{{version}}/relationship/groups/list` | RelationshipController | 查询群组列表 |
| GET | `/business/api/{{version}}/relationship/newFriends/list` | RelationshipController | 查询好友请求列表 |
| POST | `/business/api/{{version}}/relationship/getFriendInfo` | RelationshipController | 查询好友信息 |
| POST | `/business/api/{{version}}/relationship/search/getFriendInfoList` | RelationshipController | 搜索用户 |
| POST | `/business/api/{{version}}/relationship/requestContact` | RelationshipController | 添加好友 |
| POST | `/business/api/{{version}}/relationship/approveContact` | RelationshipController | 审批好友请求 |
| POST | `/business/api/{{version}}/relationship/deleteFriendById` | RelationshipController | 删除好友 |
| POST | `/business/api/{{version}}/relationship/updateFriendRemark` | RelationshipController | 修改好友备注 |
| POST | `/business/api/{{version}}/chat/list` | ChatController | 查询会话列表 |
| POST | `/business/api/{{version}}/chat/read` | ChatController | 标记已读 |
| GET | `/business/api/{{version}}/chat/one` | ChatController | 查询单个会话 |
| POST | `/business/api/{{version}}/chat/create` | ChatController | 创建会话 |
| POST | `/business/api/{{version}}/chat/update` | ChatController | 更新会话设置 |
| POST | `/business/api/{{version}}/chat/clear` | ChatController | 清空聊天记录 |
| GET | `/business/api/{{version}}/sticker/pack/{packId}` | StickerController | 查询表情包详情 |
| GET | `/business/api/{{version}}/sticker/pack/list` | StickerController | 列出所有表情包 |
| GET | `/business/api/{{version}}/sticker/pack/{packId}/items` | StickerController | 列出表情包内的所有表情 |
| GET | `/business/api/{{version}}/sticker/item/{emojiId}` | StickerController | 查询表情详情 |
| GET | `/business/api/{{version}}/sticker/item/{emojiId}/download` | StickerController | 获取表情文件 |

### message

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| POST | `/message/api/{{version}}/message/single` | MessageController | 发送单聊消息 |
| POST | `/message/api/{{version}}/message/group` | MessageController | 发送群聊消息 |
| POST | `/message/api/{{version}}/message/media/video` | MessageController | 发送视频消息 |
| POST | `/message/api/{{version}}/message/recall` | MessageController | 消息操作 |
| POST | `/message/api/{{version}}/message/ack` | MessageController | 消息确认 |
| POST | `/message/api/{{version}}/message/offline/replay` | MessageController | 离线补发 |
| POST | `/message/api/{{version}}/message/single/list` | MessageController | 拉取私聊消息列表 |
| POST | `/message/api/{{version}}/message/group/list` | MessageController | 拉取群聊消息列表 |

### leaf

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| GET | `/gen/api/{{version}}/generator/id` | IdController | 生成单个ID |
| GET | `/gen/api/{{version}}/generator/ids` | IdController | 批量生成ID |

### oss

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| GET | `/oss/api/{{version}}/file/multipart/check` | FileController | 校验文件是否存在 |
| POST | `/oss/api/{{version}}/file/multipart/init` | FileController | 分片初始化 |
| POST | `/oss/api/{{version}}/file/multipart/merge` | FileController | 完成上传 |
| GET | `/oss/api/{{version}}/file/multipart/isExits` | FileController | 判断文件是否存在 |
| POST | `/oss/api/{{version}}/file/upload` | FileController | 上传 |
| GET | `/oss/api/{{version}}/file/download` | FileController | 文件下载 |
| GET | `/oss/api/{{version}}/file/md5` | FileController | 获取文件md5值 |
| GET | `/oss/api/{{version}}/file/getPresignedPutUrl` | FileController | 获取文件url |
| POST | `/oss/api/{{version}}/media/image/upload` | MediaController | 上传图片文件 |
| POST | `/oss/api/{{version}}/media/avatar/upload` | MediaController | 上传头像文件 |
| GET | `/oss/api/{{version}}/media/image-url` | MediaController | 获取文件url |
| GET | `/oss/api/{{version}}/media/audio-url` | MediaController | 获取文件url |
| POST | `/oss/api/{{version}}/media/audio/upload` | MediaController | 上传音频文件 |

### database

| Method | Path | Controller | Summary |
| --- | --- | --- | --- |
| GET | `/database/api/{{version}}/database/system/notice/user/selectOne` | ImSystemNoticeUserController | 根据主键获取通知用户记录 |
| GET | `/database/api/{{version}}/database/system/notice/user/selectListByUserId` | ImSystemNoticeUserController | 按用户查询通知列表 |
| POST | `/database/api/{{version}}/database/system/notice/user/insert` | ImSystemNoticeUserController | 创建通知用户记录 |
| POST | `/database/api/{{version}}/database/system/notice/user/batchInsert` | ImSystemNoticeUserController | 批量创建通知用户记录 |
| PUT | `/database/api/{{version}}/database/system/notice/user/update` | ImSystemNoticeUserController | 更新通知用户记录 |
| DELETE | `/database/api/{{version}}/database/system/notice/user/deleteById` | ImSystemNoticeUserController | 删除通知用户记录 |
| GET | `/database/api/{{version}}/database/group/selectList` | ImGroupController | 查询用户所在群列表 |
| GET | `/database/api/{{version}}/database/group/selectOne` | ImGroupController | 根据群ID获取群信息 |
| POST | `/database/api/{{version}}/database/group/insert` | ImGroupController | 创建群 |
| PUT | `/database/api/{{version}}/database/group/update` | ImGroupController | 更新群信息 |
| DELETE | `/database/api/{{version}}/database/group/deleteById` | ImGroupController | 删除群 |
| GET | `/database/api/{{version}}/database/outbox/selectList` | IMOutboxController | 查询Outbox消息列表 |
| GET | `/database/api/{{version}}/database/outbox/selectOne` | IMOutboxController | 根据ID获取Outbox消息 |
| POST | `/database/api/{{version}}/database/outbox/insert` | IMOutboxController | 创建Outbox消息 |
| POST | `/database/api/{{version}}/database/outbox/batchInsert` | IMOutboxController | 批量创建Outbox消息 |
| PUT | `/database/api/{{version}}/database/outbox/update` | IMOutboxController | 更新Outbox消息 |
| DELETE | `/database/api/{{version}}/database/outbox/deleteById` | IMOutboxController | 删除Outbox消息 |
| GET | `/database/api/{{version}}/database/outbox/selectListByStatus` | IMOutboxController | 按状态查询Outbox消息 |
| PUT | `/database/api/{{version}}/database/outbox/updateStatus` | IMOutboxController | 更新Outbox消息状态 |
| PUT | `/database/api/{{version}}/database/outbox/markAsFailed` | IMOutboxController | 标记Outbox消息为失败 |
| GET | `/database/api/{{version}}/database/group/invite/selectOne` | ImGroupInviteRequestController | 根据申请单号获取群申请 |
| GET | `/database/api/{{version}}/database/group/invite/selectList` | ImGroupInviteRequestController | 查询群申请列表 |
| POST | `/database/api/{{version}}/database/group/invite/insert` | ImGroupInviteRequestController | 创建群申请 |
| POST | `/database/api/{{version}}/database/group/invite/batchInsert` | ImGroupInviteRequestController | 批量创建群申请 |
| PUT | `/database/api/{{version}}/database/group/invite/update` | ImGroupInviteRequestController | 更新群申请 |
| DELETE | `/database/api/{{version}}/database/group/invite/deleteById` | ImGroupInviteRequestController | 删除群申请 |
| GET | `/database/api/{{version}}/database/group/notice/selectList` | ImGroupNoticeController | 查询群公告列表 |
| GET | `/database/api/{{version}}/database/group/notice/selectTop` | ImGroupNoticeController | 查询置顶群公告 |
| POST | `/database/api/{{version}}/database/group/notice/insert` | ImGroupNoticeController | 创建群公告 |
| PUT | `/database/api/{{version}}/database/group/notice/update` | ImGroupNoticeController | 更新群公告 |
| GET | `/database/api/{{version}}/database/user/data/selectList` | ImUserDataController | 搜索用户数据 |
| GET | `/database/api/{{version}}/database/user/data/selectOne` | ImUserDataController | 根据用户ID获取用户数据 |
| POST | `/database/api/{{version}}/database/user/data/selectListByIds` | ImUserDataController | 根据ID列表批量获取用户数据 |
| POST | `/database/api/{{version}}/database/user/data/update` | ImUserDataController | 更新用户数据 |
| POST | `/database/api/{{version}}/database/user/data/insert` | ImUserDataController | 创建用户数据 |
| POST | `/database/api/{{version}}/database/user/data/batchInsert` | ImUserDataController | 批量创建用户数据 |
| DELETE | `/database/api/{{version}}/database/user/data/deleteById` | ImUserDataController | 删除用户数据 |
| GET | `/database/api/{{version}}/database/user/selectOne` | ImUserController | 根据用户ID获取用户信息 |
| GET | `/database/api/{{version}}/database/user/selectOneByMobile` | ImUserController | 根据手机号获取用户信息 |
| POST | `/database/api/{{version}}/database/user/selectListByIds` | ImUserController | 根据ID列表批量获取用户 |
| POST | `/database/api/{{version}}/database/user/insert` | ImUserController | 创建用户 |
| POST | `/database/api/{{version}}/database/user/batchInsert` | ImUserController | 批量创建用户 |
| PUT | `/database/api/{{version}}/database/user/update` | ImUserController | 更新用户 |
| DELETE | `/database/api/{{version}}/database/user/deleteById` | ImUserController | 删除用户 |
| GET | `/database/api/{{version}}/database/session/selectOne` | ImSessionController | 根据会话ID获取会话 |
| POST | `/database/api/{{version}}/database/session/selectListByIds` | ImSessionController | 批量获取会话 |
| POST | `/database/api/{{version}}/database/session/insert` | ImSessionController | 创建会话 |
| POST | `/database/api/{{version}}/database/session/batchInsert` | ImSessionController | 批量创建会话 |
| PUT | `/database/api/{{version}}/database/session/update` | ImSessionController | 更新会话 |
| DELETE | `/database/api/{{version}}/database/session/deleteById` | ImSessionController | 删除会话 |
| GET | `/database/api/{{version}}/database/friend/selectList` | ImFriendshipController | 查询好友列表 |
| GET | `/database/api/{{version}}/database/friend/ship/selectOne` | ImFriendshipController | 获取好友关系 |
| GET | `/database/api/{{version}}/database/friend/ship/selectByIds` | ImFriendshipController | 批量查询好友关系 |
| POST | `/database/api/{{version}}/database/friend/insert` | ImFriendshipController | 创建好友关系 |
| PUT | `/database/api/{{version}}/database/friend/update` | ImFriendshipController | 更新好友关系 |
| DELETE | `/database/api/{{version}}/database/friend/delete` | ImFriendshipController | 删除好友关系 |
| GET | `/database/api/{{version}}/database/chat/selectList` | ImChatController | 查询用户会话列表 |
| GET | `/database/api/{{version}}/database/chat/selectOne` | ImChatController | 获取单个会话信息 |
| POST | `/database/api/{{version}}/database/chat/insert` | ImChatController | 创建会话 |
| PUT | `/database/api/{{version}}/database/chat/update` | ImChatController | 更新会话 |
| DELETE | `/database/api/{{version}}/database/chat/deleteById` | ImChatController | 删除会话 |
| GET | `/database/api/{{version}}/database/system/notice/selectOne` | ImSystemNoticeController | 根据通知ID获取系统通知 |
| POST | `/database/api/{{version}}/database/system/notice/selectListByIds` | ImSystemNoticeController | 批量获取系统通知 |
| POST | `/database/api/{{version}}/database/system/notice/insert` | ImSystemNoticeController | 创建系统通知 |
| POST | `/database/api/{{version}}/database/system/notice/batchInsert` | ImSystemNoticeController | 批量创建系统通知 |
| PUT | `/database/api/{{version}}/database/system/notice/update` | ImSystemNoticeController | 更新系统通知 |
| DELETE | `/database/api/{{version}}/database/system/notice/deleteById` | ImSystemNoticeController | 删除系统通知 |
| GET | `/database/api/{{version}}/database/private/message/selectOne` | ImPrivateMessageController | 根据ID获取私聊消息 |
| GET | `/database/api/{{version}}/database/private/message/selectList` | ImPrivateMessageController | 获取会话消息列表 |
| POST | `/database/api/{{version}}/database/private/message/insert` | ImPrivateMessageController | 创建私聊消息 |
| DELETE | `/database/api/{{version}}/database/private/message/deleteById` | ImPrivateMessageController | 删除私聊消息 |
| POST | `/database/api/{{version}}/database/private/message/batchInsert` | ImPrivateMessageController | 批量创建私聊消息 |
| POST | `/database/api/{{version}}/database/private/message/saveOrUpdate` | ImPrivateMessageController | 新增或更新私聊消息 |
| PUT | `/database/api/{{version}}/database/private/message/update` | ImPrivateMessageController | 更新私聊消息 |
| GET | `/database/api/{{version}}/database/group/member/selectList` | ImGroupMemberController | 查询群成员列表 |
| GET | `/database/api/{{version}}/database/group/member/selectOne` | ImGroupMemberController | 根据群ID与成员ID获取群成员信息 |
| POST | `/database/api/{{version}}/database/group/member/insert` | ImGroupMemberController | 添加群成员 |
| POST | `/database/api/{{version}}/database/group/member/batchInsert` | ImGroupMemberController | 批量添加群成员 |
| PUT | `/database/api/{{version}}/database/group/member/update` | ImGroupMemberController | 更新群成员信息 |
| DELETE | `/database/api/{{version}}/database/group/member/deleteById` | ImGroupMemberController | 删除群成员 |
| GET | `/database/api/{{version}}/database/group/message/selectOne` | ImGroupMessageController | 根据ID获取群聊消息 |
| GET | `/database/api/{{version}}/database/group/message/selectList` | ImGroupMessageController | 获取会话消息列表 |
| POST | `/database/api/{{version}}/database/group/message/insert` | ImGroupMessageController | 创建群聊消息 |
| POST | `/database/api/{{version}}/database/group/message/batchInsert` | ImGroupMessageController | 批量创建群聊消息 |
| PUT | `/database/api/{{version}}/database/group/message/update` | ImGroupMessageController | 更新群聊消息 |
| DELETE | `/database/api/{{version}}/database/group/message/deleteById` | ImGroupMessageController | 删除群聊消息 |
| GET | `/database/api/{{version}}/database/friend/request/selectList` | ImFriendShipRequestController | 查询好友请求列表 |
| GET | `/database/api/{{version}}/database/friend/request/selectOne` | ImFriendShipRequestController | 获取单个好友请求 |
| POST | `/database/api/{{version}}/database/friend/request/insert` | ImFriendShipRequestController | 创建好友请求 |
| PUT | `/database/api/{{version}}/database/friend/request/update` | ImFriendShipRequestController | 更新好友请求 |
| DELETE | `/database/api/{{version}}/database/friend/request/deleteById` | ImFriendShipRequestController | 删除好友请求 |
| GET | `/database/api/{{version}}/database/group/ext/selectOne` | ImGroupExtController | 查询群扩展配置 |
| POST | `/database/api/{{version}}/database/group/ext/insert` | ImGroupExtController | 创建群扩展配置 |
| PUT | `/database/api/{{version}}/database/group/ext/update` | ImGroupExtController | 更新群扩展配置 |
| GET | `/database/api/{{version}}/database/session/read-cursor/selectOne` | ImSessionReadCursorController | 根据主键获取已读游标 |
| GET | `/database/api/{{version}}/database/session/read-cursor/selectOneByUserAndSession` | ImSessionReadCursorController | 按用户与会话获取已读游标 |
| GET | `/database/api/{{version}}/database/session/read-cursor/selectListByUserId` | ImSessionReadCursorController | 按用户查询已读游标列表 |
| POST | `/database/api/{{version}}/database/session/read-cursor/insert` | ImSessionReadCursorController | 创建已读游标 |
| POST | `/database/api/{{version}}/database/session/read-cursor/saveOrUpdate` | ImSessionReadCursorController | 创建或更新已读游标 |
| DELETE | `/database/api/{{version}}/database/session/read-cursor/deleteById` | ImSessionReadCursorController | 删除已读游标 |

