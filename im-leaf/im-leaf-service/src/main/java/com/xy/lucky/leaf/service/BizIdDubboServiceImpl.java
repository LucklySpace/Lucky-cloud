package com.xy.lucky.leaf.service;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.core.IdGeneratorRegistry;
import com.xy.lucky.leaf.core.IdStrategyType;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

/**
 * 业务 ID Dubbo 服务实现。
 */
@DubboService
@RequiredArgsConstructor
public class BizIdDubboServiceImpl implements ImBizIdDubboService {

    private final IdGeneratorRegistry registry;

    @Override
    public Long nextChatId() {
        return nextSnowflakeLong(BizIdKeys.CHAT);
    }

    @Override
    public Long nextSessionId() {
        return nextSnowflakeLong(BizIdKeys.SESSION);
    }

    @Override
    public Long nextGroupId() {
        return nextSnowflakeLong(BizIdKeys.GROUP);
    }

    @Override
    public Long nextGroupMemberId() {
        return nextSnowflakeLong(BizIdKeys.GROUP_MEMBER);
    }

    @Override
    public Long nextGroupMemberSortId() {
        return nextSnowflakeLong(BizIdKeys.GROUP_MEMBER_SORT);
    }

    @Override
    public Long nextGroupInviteId() {
        return nextSnowflakeLong(BizIdKeys.GROUP_INVITE);
    }

    @Override
    public Long nextGroupNoticeId() {
        return nextSnowflakeLong(BizIdKeys.GROUP_NOTICE);
    }

    @Override
    public Long nextFriendApplyId() {
        return nextSnowflakeLong(BizIdKeys.FRIEND_APPLY);
    }

    @Override
    public Long nextFriendshipRequestId() {
        return nextSnowflakeLong(BizIdKeys.FRIENDSHIP_REQUEST);
    }

    @Override
    public Long nextFriendshipId() {
        return nextSnowflakeLong(BizIdKeys.FRIENDSHIP);
    }

    @Override
    public String nextPrivateMessageId() {
        return nextSnowflakeString(BizIdKeys.PRIVATE_MESSAGE);
    }

    @Override
    public String nextGroupMessageId() {
        return nextSnowflakeString(BizIdKeys.GROUP_MESSAGE);
    }

    @Override
    public String nextGroupActionMessageId() {
        return nextSnowflakeString(BizIdKeys.GROUP_ACTION);
    }

    @Override
    public String nextMessageActionId() {
        return nextSnowflakeString(BizIdKeys.MESSAGE_ACTION);
    }

    @Override
    public String nextVideoMessageId() {
        return nextSnowflakeString(BizIdKeys.VIDEO_MESSAGE);
    }

    @Override
    public String nextCorrelationId() {
        return nextSnowflakeString(BizIdKeys.CORRELATION);
    }

    @Override
    public Long nextOfflineMessageId() {
        return nextSnowflakeLong(BizIdKeys.OFFLINE_MESSAGE);
    }

    @Override
    public Long nextOutboxId() {
        return nextSnowflakeLong(BizIdKeys.OUTBOX);
    }

    @Override
    public Long nextAuthTokenId() {
        return nextSnowflakeLong(BizIdKeys.AUTH_TOKEN);
    }

    @Override
    public String nextOssUploadId() {
        return nextUuid(BizIdKeys.OSS_UPLOAD);
    }

    @Override
    public String nextOssObjectNameToken() {
        return nextUuid(BizIdKeys.OSS_OBJECT);
    }

    private Long nextSnowflakeLong(String key) {
        IDGen generator = registry.require(IdStrategyType.SNOWFLAKE);
        IMetaId metaId = generator.getId(key);
        Long id = metaId.getLongId();
        if (id == null || id <= 0) {
            throw new GlobalException(ResultCode.LEAF_ID_GENERATE_FAILED, "生成雪花 ID 失败, key=" + key);
        }
        return id;
    }

    private String nextSnowflakeString(String key) {
        return String.valueOf(nextSnowflakeLong(key));
    }

    private String nextUuid(String key) {
        IDGen generator = registry.require(IdStrategyType.UUID);
        IMetaId metaId = generator.getId(key);
        String id = metaId.getStringId();
        if (!StringUtils.hasText(id)) {
            throw new GlobalException(ResultCode.LEAF_ID_GENERATE_FAILED, "生成 UUID 失败, key=" + key);
        }
        return id;
    }
}
