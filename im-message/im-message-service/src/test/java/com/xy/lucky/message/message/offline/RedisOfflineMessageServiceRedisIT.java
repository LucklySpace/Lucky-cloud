package com.xy.lucky.message.message.offline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 Redis 集成测试：离线队列 store → pull → ACK 的可靠性与 FIFO 语义。
 *
 * <p>回归守卫：
 * <ul>
 *   <li><b>数值入参被引号包裹</b>——服务原先注入 {@code RedisTemplate<String,Object>}（value 用
 *       {@code GenericJackson2Json}），脚本入参走 value 序列化器会把 {@code "500"} 序列化成带引号的
 *       JSON 字符串，{@code tonumber(ARGV[1])} 得 nil、脚本早退 → pull 永远拉不到、也不删除。
 *       改用 {@link StringRedisTemplate}（与 {@code SessionSequenceRedis} 同款）后入参原样传递。</li>
 *   <li><b>破坏性 pull 丢消息</b>——pull 后、写 Outbox 前若进程崩溃，已删除记录无法恢复。
 *       现在 pull 非破坏，只有客户端 ACK 才按 messageId 删除。</li>
 *   <li><b>LPUSH 导致倒序</b>——List 头部最新，补投必须反转为最旧优先。</li>
 *   <li><b>雪花 ID 精度</b>——ACK Lua 不可用 cjson number 比较超过 2^53 的 ID。</li>
 * </ul>
 *
 * <p>门控：仅当 {@code RUN_REDIS_IT=true} 时运行（CI 起 Redis 服务后开启）；本地/PR 默认跳过。
 * Redis 地址取自环境变量，缺省连本地。
 */
class RedisOfflineMessageServiceRedisIT {

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void pullIsCrashSafeAndAckRemovesRecords() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            for (int i = 1; i <= 5; i++) {
                service.store(userId, record(i, "{\"code\":1000,\"n\":" + i + "}"));
            }

            List<OfflineMessageRecord> first = service.pull(userId, 10);
            assertThat(first).extracting(OfflineMessageRecord::messageId)
                    .containsExactly(1L, 2L, 3L, 4L, 5L);

            // pull 后模拟进程崩溃：记录仍在，重启后可再次补投，不丢。
            assertThat(template.opsForList().size(key)).isEqualTo(5L);
            assertThat(service.pull(userId, 10)).extracting(OfflineMessageRecord::messageId)
                    .containsExactly(1L, 2L, 3L, 4L, 5L);

            for (long id = 1; id <= 5; id++) {
                service.acknowledgeDelivered(userId, String.valueOf(id));
            }
            assertThat(template.hasKey(key)).isFalse();
            assertThat(service.pull(userId, 10)).isEmpty();
        } finally {
            template.delete(key);
            connectionFactory.destroy();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void ackSupportsSnowflakeIdsBeyondLuaIntegerPrecision() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            long snowflakeId = 9_223_372_036_854_000_001L;
            service.store(userId, record(snowflakeId, "{\"code\":1000}"));

            assertThat(service.pull(userId, 3)).extracting(OfflineMessageRecord::messageId)
                    .containsExactly(snowflakeId);
            service.acknowledgeDelivered(userId, String.valueOf(snowflakeId));
            assertThat(template.hasKey(key)).isFalse();
        } finally {
            template.delete(key);
            connectionFactory.destroy();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void partialPullAlwaysReturnsOldestUnackedRecords() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            for (int i = 1; i <= 5; i++) {
                service.store(userId, record(i, "{\"code\":1000,\"n\":" + i + "}"));
            }

            List<OfflineMessageRecord> partial = service.pull(userId, 2);
            assertThat(partial).extracting(OfflineMessageRecord::messageId).containsExactly(1L, 2L);
            assertThat(template.opsForList().size(key)).isEqualTo(5L);

            service.acknowledgeDelivered(userId, "1");
            service.acknowledgeDelivered(userId, "2");
            assertThat(service.pull(userId, 2)).extracting(OfflineMessageRecord::messageId)
                    .containsExactly(3L, 4L);
        } finally {
            template.delete(key);
            connectionFactory.destroy();
        }
    }

    private OfflineMessageRecord record(long messageId, String payload) {
        return OfflineMessageRecord.builder()
                .messageId(messageId)
                .messageType(1000)
                .payload(payload)
                .build();
    }

    private LettuceConnectionFactory connectToRedis() {
        String host = env("REDIS_HOST", "127.0.0.1");
        int port = Integer.parseInt(env("REDIS_PORT", "6379"));
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
        String password = System.getenv("REDIS_PASSWORD");
        if (StringUtils.hasText(password)) {
            config.setPassword(RedisPassword.of(password));
        }
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }

    /** 与 {@code RedisOfflineMessageService} 的生产注入一致：Spring Boot 自动装配的 StringRedisTemplate（全 String 序列化）。 */
    private StringRedisTemplate appRedisTemplate(LettuceConnectionFactory factory) {
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return template;
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return StringUtils.hasText(value) ? value : fallback;
    }
}
