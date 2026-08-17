package com.xy.lucky.business.listener;

import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import com.xy.lucky.utils.time.DateTimeUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.KeyExpirationEventMessageListener;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.UUID;

/**
 * 监听禁言到期
 */
@Slf4j
@Component
public class MuteExpireListener extends KeyExpirationEventMessageListener {

    private static final String PREFIX = RedisKeys.Mute.PREFIX;
    private static final String GROUP_ALL = PREFIX + "ga:";
    private static final String GROUP_USER = PREFIX + "g:";
    /**
     * 多实例去重键前缀。<b>刻意不以 {@code im:mute:} 开头</b>：否则该键 30s 后自身过期时，
     * 又会被本监听器当成禁言键处理并再次创建去重键，形成无限递归。
     */
    private static final String CLAIM_PREFIX = "mute-expire-claim:";
    private static final Duration CLAIM_TTL = Duration.ofSeconds(30);

    @DubboReference
    private MessageDubboService messageDubboService;

    private final GroupDomainRepository groupDomainRepository;
    private final StringRedisTemplate stringRedisTemplate;

    public MuteExpireListener(RedisMessageListenerContainer listenerContainer,
                              GroupDomainRepository groupDomainRepository,
                              StringRedisTemplate stringRedisTemplate) {
        super(listenerContainer);
        this.groupDomainRepository = groupDomainRepository;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 监听到期
     */
    @Override
    public void onMessage(Message message, byte[] pattern) {
        String key = message.toString();
        boolean groupAll = key.startsWith(GROUP_ALL);
        boolean groupUser = !groupAll && key.startsWith(GROUP_USER);
        // 只处理群「全员/个人」禁言到期；用户全局(u:)、私聊(p:)禁言及其它键一律忽略（不占用去重键）
        if (!groupAll && !groupUser) {
            return;
        }
        // 过期事件会广播到所有订阅实例：SETNX 抢占，只让第一个实例处理，避免多实例重复发通知
        if (!claimExpiry(key)) {
            return;
        }
        if (groupAll) {
            handleGroupAllUnmute(key.substring(GROUP_ALL.length()));
        } else {
            handleGroupUserUnmute(key.substring(GROUP_USER.length()));
        }
    }

    /**
     * 多实例去重：抢到去重键返回 true（本实例负责处理），否则 false（已有实例处理）。
     * Redis 异常时保守放行——宁可重复通知，也不漏发解除通知。
     */
    private boolean claimExpiry(String expiredKey) {
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.opsForValue()
                    .setIfAbsent(CLAIM_PREFIX + expiredKey, "1", CLAIM_TTL));
        } catch (Exception e) {
            log.warn("禁言到期去重失败，保守放行: key={}, err={}", expiredKey, e.getMessage());
            return true;
        }
    }

    /**
     * 群组全体禁言到期。到期由系统触发、无具体操作者，故用群主作群消息 fromId
     * （群消息 fromId 有用户外键约束，不能用系统用户 0）。
     */
    private void handleGroupAllUnmute(String raw) {
        String groupId = extractId(raw);
        Long ownerId = resolveOwnerId(groupId);
        if (ownerId == null) {
            log.warn("群全员禁言到期但无法解析群主，跳过解除通知: groupId={}", groupId);
            return;
        }
        sendGroupTip(groupId, String.valueOf(ownerId), "群禁言已解除");
    }

    /**
     * 群组用户禁言到期。key 格式为 {@code {groupId}:userId}，用被解禁用户本人作 fromId。
     */
    private void handleGroupUserUnmute(String raw) {
        int idx = raw.indexOf(':');
        if (idx < 0) {
            return;
        }
        String groupId = extractId(raw.substring(0, idx));
        String userId = raw.substring(idx + 1);
        if (!StringUtils.hasText(userId)) {
            return;
        }
        sendGroupTip(groupId, userId, "用户已解除禁言");
    }

    /**
     * 解析群主 ID，用于全员禁言到期通知的 fromId。
     */
    private Long resolveOwnerId(String groupId) {
        try {
            ImGroupPo group = groupDomainRepository.queryGroup(Long.parseLong(groupId));
            return group == null ? null : group.getOwnerId();
        } catch (Exception e) {
            log.warn("解析群主失败: groupId={}, err={}", groupId, e.getMessage());
            return null;
        }
    }

    /**
     * 发送群禁言解除提示消息（TIP）。
     */
    private void sendGroupTip(String groupId, String fromId, String text) {
        messageDubboService.sendGroupMessage(
                IMGroupMessage.builder()
                        .groupId(groupId)
                        .fromId(fromId)
                        // im-message 强制客户端请求 ID 非空；解禁提示可合法重复，随机生成勿用确定性 ID
                        .messageTempId("sys-" + UUID.randomUUID())
                        .messageType(IMessageType.GROUP_MESSAGE.getCode())
                        .messageContentType(IMessageContentType.TIP.getCode())
                        .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                        .readStatus(IMessageReadStatus.UNREAD.getCode())
                        .messageBody(new IMessage.TextMessageBody().setText(text))
                        .build()
        );
    }

    /**
     * 解析 {groupId} 或普通 groupId
     */
    private String extractId(String value) {
        if (value.length() > 2 && value.charAt(0) == '{') {
            int end = value.indexOf('}');
            if (end > 1) {
                return value.substring(1, end);
            }
        }
        return value;
    }
}
