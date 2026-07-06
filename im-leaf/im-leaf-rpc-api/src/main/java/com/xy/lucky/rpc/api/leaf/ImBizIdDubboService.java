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

    String nextGroupMessageId();

    String nextGroupActionMessageId();

    String nextMessageActionId();

    String nextVideoMessageId();

    String nextCorrelationId();

    Long nextOfflineMessageId();

    Long nextOutboxId();

    Long nextAuthTokenId();

    String nextOssUploadId();

    String nextOssObjectNameToken();
}
