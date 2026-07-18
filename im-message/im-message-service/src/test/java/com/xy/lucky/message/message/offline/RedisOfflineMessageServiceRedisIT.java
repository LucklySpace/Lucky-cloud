package com.xy.lucky.message.message.offline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 Redis 集成测试：离线队列 store → pull 的<b>清空语义边界</b>与拉取往返。
 *
 * <p>回归守卫（两处曾同时存在的坑，本测试断言二者都已修复）：
 * <ul>
 *   <li><b>数值入参被引号包裹</b>——服务原先注入 {@code RedisTemplate<String,Object>}（value 用
 *       {@code GenericJackson2Json}），脚本入参走 value 序列化器会把 {@code "500"} 序列化成带引号的
 *       JSON 字符串，{@code tonumber(ARGV[1])} 得 nil、脚本早退 → pull 永远拉不到、也不删除。
 *       改用 {@link StringRedisTemplate}（与 {@code SessionSequenceRedis} 同款）后入参原样传递。</li>
 *   <li><b>整批弹光不删除</b>——{@code cnt >= size} 时 {@code startIdx == 0}，旧脚本执行
 *       {@code LTRIM key 0 -1}，而 Redis 中 {@code [0,-1]} = 保留整表 = 不删；重连补投会重复
 *       （乃至无限）下发同一批。修复后整批弹光走 {@code DEL key}，partial pull 仍走 {@code LTRIM}。</li>
 * </ul>
 *
 * <p>门控：仅当 {@code RUN_REDIS_IT=true} 时运行（CI 起 Redis 服务后开启）；本地/PR 默认跳过。
 * Redis 地址取自环境变量，缺省连本地。
 */
class RedisOfflineMessageServiceRedisIT {

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void fullDrainByLargerMaxEmptiesQueueSoRepeatedPullNeverDuplicates() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            for (int i = 1; i <= 5; i++) {
                service.store(userId, record(i, "{\"code\":1000,\"n\":" + i + "}"));
            }

            // max(10) > size(5) → 整批弹光，命中曾经出 bug 的 startIdx==0 分支
            List<OfflineMessageRecord> first = service.pull(userId, 10);
            assertThat(first).extracting(OfflineMessageRecord::messageId)
                    .containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);

            // 核心不变量：拉光后 Redis 里不得残留，否则重连补投会重复下发
            assertThat(template.hasKey(key)).isFalse();
            assertThat(service.pull(userId, 10)).isEmpty();
        } finally {
            template.delete(key);
            connectionFactory.destroy();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void fullDrainByExactMaxEmptiesQueue() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            for (int i = 1; i <= 3; i++) {
                service.store(userId, record(i, "{\"code\":1000,\"n\":" + i + "}"));
            }

            // max(3) == size(3) → 同样是 startIdx==0 的整批弹光边界
            assertThat(service.pull(userId, 3)).hasSize(3);
            assertThat(template.hasKey(key)).isFalse();
            assertThat(service.pull(userId, 3)).isEmpty();
        } finally {
            template.delete(key);
            connectionFactory.destroy();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void partialPullKeepsRemainderThenFinalDrainLeavesNothing() {
        LettuceConnectionFactory connectionFactory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(connectionFactory);
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);

        String userId = "redis-it-" + UUID.randomUUID();
        String key = "im:offline:message:" + userId;
        try {
            for (int i = 1; i <= 5; i++) {
                service.store(userId, record(i, "{\"code\":1000,\"n\":" + i + "}"));
            }

            // partial pull（startIdx=3>0）走 LTRIM，保留较新的 3 条
            List<OfflineMessageRecord> partial = service.pull(userId, 2);
            assertThat(partial).hasSize(2);
            assertThat(template.opsForList().size(key)).isEqualTo(3L);

            // 再一次拉光剩余 3 条 → 整批弹光，队列必须清空
            List<OfflineMessageRecord> drain = service.pull(userId, 10);
            assertThat(drain).hasSize(3);
            assertThat(template.hasKey(key)).isFalse();
            assertThat(service.pull(userId, 10)).isEmpty();

            // partial + drain 合计恰好覆盖全部 5 条，无遗漏无重复
            List<Long> all = new ArrayList<>();
            partial.forEach(r -> all.add(r.messageId()));
            drain.forEach(r -> all.add(r.messageId()));
            assertThat(all).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);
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
