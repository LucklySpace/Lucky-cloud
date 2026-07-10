package com.xy.lucky.message.sequence;

import com.xy.lucky.message.redis.SessionSequenceRedis;
import com.xy.lucky.message.repository.MessageDataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

/**
 * 会话序号分配器装配。把「向 Redis 预留序号块 + 冷启动加载 DB 最大序号」的基础设施动作，
 * 注入为 {@link SessionSequenceAllocator} 的 {@link SessionSequenceAllocator.BlockReserver}，
 * 使分配器本体保持纯逻辑可单测。
 */
@Configuration
public class SessionSequenceConfig {

    /** 序号计数器 Redis key 前缀（块式 INCRBY 与历史逐条 INCR 共用同一 key，高水位一致）。 */
    public static final String SESSION_SEQUENCE_KEY_PREFIX = "im:message:session:sequence:";

    @Bean
    public SessionSequenceAllocator sessionSequenceAllocator(
            SessionSequenceRedis sessionSequenceRedis,
            MessageDataRepository messageDataRepository,
            @Value("${lucky.im.message.sequence.block-size:1}") int blockSize,
            @Value("${lucky.im.message.sequence.max-sessions:100000}") int maxSessions) {

        SessionSequenceAllocator.BlockReserver reserver = (sessionId, groupSession, step) -> {
            String key = SESSION_SEQUENCE_KEY_PREFIX + sessionId;
            long top = sessionSequenceRedis.reserveBlock(key, null, step);
            if (top == -1L) {
                // 冷启动：key 不存在，用已持久化的会话最大序号作 baseline 后重试
                Long baseline = groupSession
                        ? messageDataRepository.maxSequenceForGroupSession(sessionId)
                        : messageDataRepository.maxSequenceForPrivateSession(sessionId);
                top = sessionSequenceRedis.reserveBlock(key, Optional.ofNullable(baseline).orElse(0L), step);
            }
            return top;
        };
        return new SessionSequenceAllocator(reserver, blockSize, maxSessions);
    }
}
