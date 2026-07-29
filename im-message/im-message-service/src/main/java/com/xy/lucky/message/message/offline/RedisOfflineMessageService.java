package com.xy.lucky.message.message.offline;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;

/**
 * 基于 Redis List 的离线消息实现，按<b>用户</b>维度存储并在补发时读取。
 * 队列原语（LPUSH / 非破坏性最旧优先拉取 / 按 messageId 删除）统一委托 {@link OfflineRedisQueue}，
 * 见其类注释的正确性要点。per-device 维度的 {@code DeviceSyncStore} 复用同一原语。
 */
@Service
@RequiredArgsConstructor
public class RedisOfflineMessageService implements OfflineMessageService {

    private static final String OFFLINE_KEY_PREFIX = "im:offline:message:";
    private static final Duration OFFLINE_TTL = Duration.ofDays(1);

    // 必须用 StringRedisTemplate（原因见 OfflineRedisQueue）；与 SessionSequenceRedis 同款。
    private final StringRedisTemplate redisTemplate;

    @Override
    public void store(String userId, OfflineMessageRecord record) {
        if (!StringUtils.hasText(userId) || record == null) {
            return;
        }
        OfflineRedisQueue.store(redisTemplate, buildKey(userId), record, OFFLINE_TTL);
    }

    @Override
    public List<OfflineMessageRecord> pull(String userId, int max) {
        if (!StringUtils.hasText(userId)) {
            return List.of();
        }
        return OfflineRedisQueue.pull(redisTemplate, buildKey(userId), max);
    }

    @Override
    public void acknowledgeDelivered(String userId, String messageId) {
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(messageId)) {
            return;
        }
        OfflineRedisQueue.ackByMessageId(redisTemplate, buildKey(userId), messageId);
    }

    private String buildKey(String userId) {
        return OFFLINE_KEY_PREFIX + userId;
    }
}
