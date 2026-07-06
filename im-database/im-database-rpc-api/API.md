# im-database-rpc-api API 基线文档

## 概述

`im-database-rpc-api` 当前对外提供 **20 个** Dubbo 服务接口，本文档只描述当前源码中真实存在且仍在使用的接口签名与数据边界。

本文档用于替代旧版长文档，明确以下基线：

- 统一使用 `create` / `createBatch` / `modify` / `removeOne` 命名，不再使用 `creat*`
- 主键、关联键、业务 ID 统一使用 `Long`
- 公共审计字段统一来自 `BasePo`：`shardKey`、`creator`、`createTime`、`updater`、`updateTime`、`deleted`、`deletedTime`、`deleter`、`version`
- 时间字段已从旧的毫秒时间戳逐步切换为 `LocalDateTime`
- 群组模型已拆分为 `im_group_base`、`im_group_member`、`im_group_apply`、`im_group_ext`、`im_group_notice`
- 消息按业务域拆分为三张物理表：`im_private_message`、`im_group_message`、`im_system_message`，分别对应 `ImPrivateMessagePo`、`ImGroupMessagePo`、`ImSystemMessagePo`
- 旧文档中的 `String userId/groupId/messageId`、`delFlag`、`im_single_message`、`im_group_message`、`ImUserEmojiPackDubboService` 等内容均已失效

## 通用约束

### BasePo

```java
public class BasePo {
    private Long shardKey;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
    private LocalDateTime deletedTime;
    private String deleter;
    private Integer version;
}
```

### 群组模型

- `ImGroupPo` 对应 `im_group_base`，只承载群基础信息
- `ImGroupMemberPo` 对应 `im_group_member`，承载成员、角色、禁言、状态
- `ImGroupInviteRequestPo` 对应 `im_group_apply`，承载入群申请与邀请审批
- `ImGroupExtPo` 对应 `im_group_ext`，承载入群方式、邀请方式、全员禁言、撤回等扩展配置
- `ImGroupNoticePo` 对应 `im_group_notice`，承载公告内容与置顶版本
- `ImGroupPo` 已不再承载旧字段 `notification`、`applyJoinType`、`mute`

### 消息模型

| PO | 表 | 分片键 | Dubbo 服务 |
|----|-----|--------|------------|
| `ImPrivateMessagePo` | `im_private_message` | `session_id` | `ImPrivateMessageDubboService` |
| `ImGroupMessagePo` | `im_group_message` | `session_id` | `ImGroupMessageDubboService` |
| `ImSystemMessagePo` | `im_system_message` | `to_user_id` | `ImSystemMessageDubboService` |

说明：

- 已废弃统一消息表 `im_message` 及 `ImMessagePo`；会话内私聊/群聊消息均按 `sessionId + sequence` 分页
- 系统消息按接收用户 `to_user_id` 分片，无 `session_id` / `sequence`
- 跨表会话摘要等内存视图使用 `SessionMessageHead`（domain 层，非持久化 PO）

## 服务清单

当前有效接口共 20 个：

1. `ImUserDubboService`
2. `ImUserDataDubboService`
3. `ImFriendshipDubboService`
4. `ImFriendshipRequestDubboService`
5. `ImGroupDubboService`
6. `ImGroupMemberDubboService`
7. `ImGroupInviteRequestDubboService`
8. `ImGroupExtDubboService`
9. `ImGroupNoticeDubboService`
10. `ImPrivateMessageDubboService`
11. `ImGroupMessageDubboService`
12. `ImSystemMessageDubboService`
13. `ImChatDubboService`
14. `ImSessionDubboService`
15. `ImSessionReadCursorDubboService`
16. `ImOfflineMessageDubboService`
17. `ImOutboxDubboService`
18. `ImSystemNoticeDubboService`
19. `ImSystemNoticeUserDubboService`
20. `ImAuthTokenDubboService`

## 用户域

### ImUserDubboService

```java
List<ImUserPo> queryList();
ImUserPo queryOne(Long userId);
Boolean create(ImUserPo userDataPo);
Boolean createBatch(List<ImUserPo> userDataPoList);
Boolean modify(ImUserPo userDataPo);
Boolean removeOne(Long userId);
ImUserPo queryOneByMobile(String phoneNumber);
```

### ImUserDataDubboService

```java
ImUserDataPo queryOne(Long userId);
Boolean create(ImUserDataPo userDataPo);
Boolean createBatch(List<ImUserDataPo> userDataPoList);
Boolean modify(ImUserDataPo userDataPo);
List<ImUserDataPo> queryByKeyword(String keyword);
List<ImUserDataPo> queryListByIds(List<Long> userIdList);
Boolean removeOne(Long userId);
```

## 好友域

### ImFriendshipDubboService

```java
List<ImFriendshipPo> queryList(Long userId, Long minUpdateTimeMs);
ImFriendshipPo queryOne(Long userId, Long friendId);
List<ImFriendshipPo> queryListByIds(Long userId, List<Long> friendIds);
Boolean create(ImFriendshipPo friendship);
Boolean modify(ImFriendshipPo friendship);
Boolean removeOne(Long userId, Long friendId);
```

### ImFriendshipRequestDubboService

```java
List<ImFriendshipRequestPo> queryList(Long targetId, Long minUpdateTimeMs);
ImFriendshipRequestPo queryOne(Long applyId);
Boolean create(ImFriendshipRequestPo request);
Boolean modify(ImFriendshipRequestPo request);
Boolean removeOne(Long id);
Boolean modifyStatus(Long applyId, Short status);
```

说明：

- 好友申请查询主键是 `applyId`
- 删除接口入参是表主键 `id`
- 状态字段已统一为 `Short`

## 群组域

### ImGroupDubboService

```java
List<ImGroupPo> queryList(Long userId);
List<ImGroupPo> queryListByIds(List<Long> groupIdList);
ImGroupPo queryOne(Long groupId);
Boolean create(ImGroupPo groupPo);
Boolean modify(ImGroupPo groupPo);
Boolean createBatch(List<ImGroupPo> list);
Boolean removeOne(Long groupId);
```

`ImGroupPo` 当前关键字段示意：

```java
@TableName("im_group_base")
public class ImGroupPo extends BasePo {
    private Long groupId;
    private Long ownerId;
    private Short groupType;
    private String groupName;
    private String groupAvatar;
    private Short groupStatus;
    private Integer maxMemberCount;
    private Integer memberCount;
    private LocalDateTime lastMessageTime;
    private Long lastMessageId;
    private Long noticeVersion;
    private String groupRemark;
}
```

### ImGroupMemberDubboService

```java
List<ImGroupMemberPo> queryList(Long groupId);
ImGroupMemberPo queryOne(Long groupId, Long userId);
List<ImGroupMemberPo> queryByRole(Long groupId, Short groupRole);
Boolean removeOne(Long id);
Boolean removeByGroupId(Long groupId);
Boolean create(ImGroupMemberPo groupMember);
Boolean modify(ImGroupMemberPo groupMember);
Boolean modifyBatch(List<ImGroupMemberPo> groupMemberList);
Boolean createBatch(List<ImGroupMemberPo> groupMemberList);
Long countByGroupId(Long groupId);
```

说明：

- 已移除旧接口 `queryNinePeopleAvatar(...)`
- `queryOne` 通过 `groupId + userId` 查询成员
- `removeOne` 删除的是群成员表主键 `id`
- 角色编码使用 `Short`，不再使用旧的 `Integer role`

### ImGroupInviteRequestDubboService

```java
List<ImGroupInviteRequestPo> queryList(Long groupId, Short status, Long minUpdateTimeMs);
ImGroupInviteRequestPo queryOne(Long applyId);
Boolean create(ImGroupInviteRequestPo imGroupInviteRequestPo);
Boolean createBatch(List<ImGroupInviteRequestPo> requests);
Boolean modify(ImGroupInviteRequestPo imGroupInviteRequestPo);
Boolean removeOne(Long id);
```

说明：

- 当前群申请模型同时存在业务申请号 `applyId` 与表主键 `id`
- 审批状态、邀请来源等枚举字段均以 `Short` 为主

### ImGroupExtDubboService

```java
ImGroupExtPo queryOne(Long groupId);
Boolean create(ImGroupExtPo groupExtPo);
Boolean createOrModify(ImGroupExtPo groupExtPo);
Boolean modify(ImGroupExtPo groupExtPo);
Boolean removeOne(Long groupId);
```

`ImGroupExtPo` 负责承载以下能力：

- 入群方式 `joinType`
- 邀请方式 `inviteType`
- 搜索权限 `searchType`
- 是否允许全员禁言 `muteAll`
- 是否允许撤回 `allowRecall`
- 撤回时限 `recallTimeoutSec`
- 发言/图片/语音等级限制

### ImGroupNoticeDubboService

```java
List<ImGroupNoticePo> queryList(Long groupId);
ImGroupNoticePo queryOne(Long id);
ImGroupNoticePo queryTopOne(Long groupId);
Boolean create(ImGroupNoticePo noticePo);
Boolean modify(ImGroupNoticePo noticePo);
Boolean removeOne(Long id);
```

说明：

- 群公告已从群主表独立拆分
- 置顶公告通过 `queryTopOne(Long groupId)` 获取
- 公告版本号通过 `noticeVersion` 维护，不再写回旧 `notification` 字段

## 消息与会话域

### ImPrivateMessageDubboService

```java
List<ImPrivateMessagePo> queryList(Long sessionId, Long minSequence, Integer limit);
Long queryMaxSequenceBySession(Long sessionId);
ImPrivateMessagePo queryOne(Long messageId);
Boolean create(ImPrivateMessagePo messagePo);
Boolean createBatch(List<ImPrivateMessagePo> messagePoList);
Boolean modify(ImPrivateMessagePo messagePo);
Boolean removeOne(Long messageId);
```

### ImGroupMessageDubboService

```java
List<ImGroupMessagePo> queryList(Long sessionId, Long minSequence, Integer limit);
Long queryMaxSequenceBySession(Long sessionId);
ImGroupMessagePo queryOne(Long messageId);
Boolean create(ImGroupMessagePo messagePo);
Boolean createBatch(List<ImGroupMessagePo> messagePoList);
Boolean modify(ImGroupMessagePo messagePo);
Boolean removeOne(Long messageId);
```

### ImSystemMessageDubboService

```java
List<ImSystemMessagePo> queryListByToUser(Long toUserId, Long minSequence, Integer limit);
Long queryMaxSequenceByToUser(Long toUserId);
ImSystemMessagePo queryOne(Long messageId);
Boolean create(ImSystemMessagePo messagePo);
Boolean createBatch(List<ImSystemMessagePo> messagePoList);
Boolean modify(ImSystemMessagePo messagePo);
Boolean removeOne(Long messageId);
```

说明：

- 私聊/群聊查询签名：`sessionId + minSequence + limit`
- 系统消息查询签名：`toUserId + minSequence + limit`
- 已移除 `ImMessagePo`、`ImSingleMessageDubboService` 及统一表 `im_message`

### ImChatDubboService

```java
ImChatPo queryOne(Long userId, Long sessionId);
List<ImChatPo> queryList(Long userId, Long minLastSequence);
Boolean create(ImChatPo chatPo);
Boolean modify(ImChatPo chatPo);
Boolean createOrModify(ImChatPo chatPo);
Boolean removeOne(Long chatId);
```

说明：

- `im_chat` 表代表用户侧会话视图
- 查询维度已从旧的 `ownerId + toId + chatType` 收敛到 `userId + sessionId`

### ImSessionDubboService

```java
ImSessionPo queryOne(Long sessionId);
List<ImSessionPo> queryListByIds(List<Long> sessionIds);
ImSessionPo queryOneBySingleUsers(Long userAId, Long userBId);
ImSessionPo queryOneByGroupId(Long groupId);
Boolean create(ImSessionPo sessionPo);
Boolean createBatch(List<ImSessionPo> sessionPoList);
Boolean modify(ImSessionPo sessionPo);
Boolean removeOne(Long sessionId);
```

说明：

- `im_session` 是消息会话主表
- 单聊按双方用户查询，群聊按群 ID 查询
- 上层业务在构建消息、会话视图、已读游标时应优先依赖 `sessionId`

### ImSessionReadCursorDubboService

```java
ImSessionReadCursorPo queryOne(Long id);
ImSessionReadCursorPo queryOneByUserAndSession(Long userId, Long sessionId);
List<ImSessionReadCursorPo> queryListByUserId(Long userId);
Boolean create(ImSessionReadCursorPo cursorPo);
Boolean createOrModify(ImSessionReadCursorPo cursorPo);
Boolean removeOne(Long id);
```

### IMOfflineMessageDubboService

```java
Boolean create(IMOfflineMessagePo offlineMessagePo);
Boolean createBatch(List<IMOfflineMessagePo> list);
List<IMOfflineMessagePo> pullAndRemoveByUserId(Long userId, Integer limit, LocalDateTime nowTime);
```

说明：

- 离线消息拉取接口会执行拉取并删除
- 过期判断基于 `LocalDateTime nowTime`

## Outbox 与通知域

### IMOutboxDubboService

```java
List<IMOutboxPo> queryList();
IMOutboxPo queryOne(Long id);
Boolean create(IMOutboxPo outboxPo);
Boolean createBatch(List<IMOutboxPo> list);
Boolean modify(IMOutboxPo outboxPo);
boolean createOrModify(IMOutboxPo outboxPo);
Boolean removeOne(Long id);
List<IMOutboxPo> queryByStatus(Short status, Integer limit);
List<IMOutboxPo> queryByMessageIdAndStatus(Long messageId, Short status, Integer limit);
Boolean modifyStatus(Long id, Short status, Integer attempts);
Boolean modifyToFailed(Long id, String lastError, Integer attempts);
```

说明：

- Outbox 状态已统一为 `Short` 编码，不再使用字符串状态
- 支持按 `messageId + status` 幂等查询当前投递记录
- `modifyToFailed(...)` 用于失败落账与错误信息回写

### ImSystemNoticeDubboService

```java
ImSystemNoticePo queryOne(Long noticeId);
List<ImSystemNoticePo> queryListByIds(List<Long> noticeIds);
Boolean create(ImSystemNoticePo noticePo);
Boolean createBatch(List<ImSystemNoticePo> noticePoList);
Boolean modify(ImSystemNoticePo noticePo);
Boolean removeOne(Long noticeId);
```

### ImSystemNoticeUserDubboService

```java
ImSystemNoticeUserPo queryOne(Long id);
List<ImSystemNoticeUserPo> queryListByUserId(Long userId, Short readStatus);
Boolean create(ImSystemNoticeUserPo noticeUserPo);
Boolean createBatch(List<ImSystemNoticeUserPo> noticeUserPoList);
Boolean modify(ImSystemNoticeUserPo noticeUserPo);
Boolean removeOne(Long id);
```

说明：

- 系统通知主表与用户投递表已拆分
- 用户维度读取状态使用 `Short readStatus`

## 认证域

### ImAuthTokenDubboService

```java
Boolean create(ImAuthTokenPo token);
Boolean markUsedByRefreshHash(String refreshTokenHash);
Boolean revokeByAccessHash(String accessTokenHash, String reason);
Boolean revokeByRefreshHash(String refreshTokenHash, String reason);
```

说明：

- 当前认证令牌接口仍以令牌哈希字符串为查询条件
- 该接口属于认证子域特例，不参与 IM 业务主键 Long 化的实体主键规则

## 已移除或失效的旧文档内容

以下内容不应再作为开发依据：

- `creat(...)`、`creatBatch(...)`
- `String userId`、`String groupId`、`String messageId`
- `BasePo.delFlag`
- `ImGroupPo.notification`
- `ImGroupPo.applyJoinType`
- `ImGroupPo.mute`
- `ImUserEmojiPackDubboService`
- 旧消息表叙述 `im_single_message`、`im_group_message`
- 旧会话查询签名 `queryOne(String ownerId, String toId, Integer chatType)`
- 旧群成员接口 `queryNinePeopleAvatar(...)`
- 旧字符串 Outbox 状态 `PENDING`、`SENT`、`FAILED`、`DLX` 作为 RPC 入参的写法

## 总结

当前 `im-database-rpc-api` 已完成接口层基线收敛，后续上层模块调用应以本文档和接口源码为准：

- 统一使用 `Long` 主键和关联键
- 统一使用 `deleted` 软删语义
- 群组读取应按五表模型聚合
- 消息读写应按分表 PO（`ImPrivateMessagePo` / `ImGroupMessagePo` / `ImSystemMessagePo`）建模
- Outbox、离线消息、已读游标均已切到新 schema 语义
