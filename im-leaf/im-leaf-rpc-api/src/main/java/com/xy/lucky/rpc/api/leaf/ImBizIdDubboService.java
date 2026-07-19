package com.xy.lucky.rpc.api.leaf;

/**
 * 业务 ID 生成 Dubbo 接口。
 * <p>
 * 各业务模块直接调用对应方法，无需再传递 strategy / key 或做类型转换。
 */
public interface ImBizIdDubboService {

    Long nextChatId();

    Long nextSessionId();

    Long nextGroupId();

    Long nextGroupMemberId();

    Long nextGroupMemberSortId();

    Long nextGroupInviteId();

    Long nextGroupNoticeId();

    Long nextFriendApplyId();

    Long nextFriendshipRequestId();

    Long nextFriendshipId();

    String nextPrivateMessageId();

    /**
     * 批量申请单聊消息 ID。
     * <p>发送热路径每条消息一次 {@link #nextPrivateMessageId()} 会产生逐条 Dubbo 往返；
     * 雪花 ID 在服务端是内存生成，调用方可预取一段本地缓存，把 N 次 RPC 摊薄成 1 次。
     *
     * @param count 需要的 ID 个数（{@code <=0} 返回空列表）
     */
    java.util.List<String> nextPrivateMessageIds(int count);

    String nextGroupMessageId();

    String nextGroupActionMessageId();

    String nextMessageActionId();

    String nextVideoMessageId();

    String nextCorrelationId();

    Long nextOfflineMessageId();

    /**
     * 批量申请离线消息 ID。
     * <p>群消息扇出到 N 个离线用户时，逐个 {@link #nextOfflineMessageId()} 会产生 N 次 Dubbo 往返；
     * 而雪花 ID 在服务端是内存生成，故一次调用批量返回，把 N 次 RPC 压成 1 次。
     *
     * @param count 需要的 ID 个数（{@code <=0} 返回空列表）
     */
    java.util.List<Long> nextOfflineMessageIds(int count);

    Long nextOutboxId();

    Long nextAuthTokenId();

    String nextOssUploadId();

    String nextOssObjectNameToken();
}
