package com.xy.lucky.message.e2e;

import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.RedisOfflineMessageService;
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
 * 冒烟 e2e：离线消息 store → pull 经<b>真实 Redis</b> 往返。
 *
 * <p>验证「上线前最易在新环境炸掉」的一环——Redis 连接 + 序列化 + 离线补投存储的 Lua 拉取/ACK 路径联通。
 * 用与 {@code RedisOfflineMessageService} 生产注入一致的 {@link StringRedisTemplate}（全 String 序列化），
 * 确保测到的是真实序列化行为，而非测试专用配置。
 *
 * <p>门控：仅当 {@code RUN_E2E=true} 时运行（CI 的 e2e job 起 Redis 服务容器后开启）；
 * 本地/PR 默认不设该变量 → 自动跳过，不拖慢快速编译门禁。Redis 地址取自环境变量，缺省连本地。
 *
 * <p>断言真实 Redis 上的关键可靠性不变量：FIFO、pull 非破坏（模拟 pull 后进程崩溃）、
 * 仅客户端 ACK 删除。这样 Redis 作为 DB 故障兜底时不会形成“弹出后、入 Outbox 前”丢失窗口。
 */
@EnabledIfEnvironmentVariable(named = "RUN_E2E", matches = "true")
class OfflineMessageRedisE2ESmokeTest {

    @Test
    void offlineStoreThenPullRoundTripsThroughRealRedis() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "e2e-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            service.store(userId, record(1L, "{\"code\":1000,\"n\":1}"));
            service.store(userId, record(2L, "{\"code\":1000,\"n\":2}"));
            service.store(userId, record(3L, "{\"code\":1000,\"n\":3}"));

            List<OfflineMessageRecord> pulled = service.pull(userId, 10);

            assertThat(pulled).hasSize(3);
            assertThat(pulled).extracting(OfflineMessageRecord::messageId)
                    .containsExactly(1L, 2L, 3L);
            assertThat(pulled).allSatisfy(r -> assertThat(r.payload()).isNotBlank());

            // 模拟 pull 后、写 Outbox 前进程崩溃：再次 pull 仍能读到同一批，不丢。
            assertThat(service.pull(userId, 10))
                    .extracting(OfflineMessageRecord::messageId)
                    .containsExactly(1L, 2L, 3L);

            service.acknowledgeDelivered(userId, "2");
            assertThat(service.pull(userId, 10))
                    .extracting(OfflineMessageRecord::messageId)
                    .containsExactly(1L, 3L);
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

    /** 与 {@code RedisOfflineMessageService} 生产注入一致：Spring Boot 自动装配的 StringRedisTemplate（全 String 序列化）。 */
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
