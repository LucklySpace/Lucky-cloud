package com.xy.lucky.message.message.offline;

import com.xy.lucky.core.enums.IMDeviceType.DeviceGroup;
import com.xy.lucky.message.config.MessageSyncProperties;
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
 * 真实 Redis 集成测试：per-device 同步存储的<b>全链路功能验证</b>——
 * 按设备槽 store/pull（FIFO、最旧优先、非破坏）→ ACK 删除 → 设备槽隔离 → 同步水位单调推进 →
 * knownSlots（精确扇出的输入）。队列原语复用共享 {@link OfflineRedisQueue}（同款 Lua）。
 *
 * <p>门控：仅当 {@code RUN_REDIS_IT=true} 时运行（CI 起 Redis 后开启）；本地/PR 默认跳过。
 * Redis 地址取自环境变量，缺省连本地 127.0.0.1:6379。
 */
class DeviceSyncStoreRedisIT {

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void perDeviceStoreDeliverAckWatermarkAndSlotIsolation() {
        LettuceConnectionFactory factory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(factory);
        DeviceSyncStore store = new DeviceSyncStore(template, new MessageSyncProperties());

        String userId = "sync-it-" + UUID.randomUUID();
        try {
            // 扇出到 MOBILE(1,2) 与 DESKTOP(3) 两个槽
            store.storeBatch(List.of(
                    new DeviceSyncStore.DeviceSyncItem(userId, DeviceGroup.MOBILE, record(1)),
                    new DeviceSyncStore.DeviceSyncItem(userId, DeviceGroup.MOBILE, record(2)),
                    new DeviceSyncStore.DeviceSyncItem(userId, DeviceGroup.DESKTOP, record(3))));

            // 槽隔离 + FIFO（最旧优先）+ 非破坏（再拉仍在）
            assertThat(store.pull(userId, DeviceGroup.MOBILE, 10))
                    .extracting(OfflineMessageRecord::messageId).containsExactly(1L, 2L);
            assertThat(store.pull(userId, DeviceGroup.DESKTOP, 10))
                    .extracting(OfflineMessageRecord::messageId).containsExactly(3L);
            assertThat(store.pull(userId, DeviceGroup.MOBILE, 10)).hasSize(2);

            // ACK 删除本槽对应项 + 推进水位；DESKTOP 不受影响
            store.acknowledgeDelivered(userId, DeviceGroup.MOBILE, "1");
            store.advanceCursor(userId, DeviceGroup.MOBILE, 1L);
            assertThat(store.pull(userId, DeviceGroup.MOBILE, 10))
                    .extracting(OfflineMessageRecord::messageId).containsExactly(2L);
            assertThat(store.pull(userId, DeviceGroup.DESKTOP, 10)).hasSize(1);

            store.acknowledgeDelivered(userId, DeviceGroup.MOBILE, "2");
            assertThat(store.pull(userId, DeviceGroup.MOBILE, 10)).isEmpty();

            // 水位单调：更小的 messageId 不回退
            store.advanceCursor(userId, DeviceGroup.MOBILE, 99L);
            store.advanceCursor(userId, DeviceGroup.MOBILE, 5L);
            assertThat(store.cursor(userId, DeviceGroup.MOBILE)).isEqualTo(99L);
        } finally {
            template.delete(List.of(
                    "im:sync:q:" + userId + ":MOBILE",
                    "im:sync:q:" + userId + ":DESKTOP",
                    "im:sync:cur:" + userId + ":MOBILE"));
            factory.destroy();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void knownSlotsReadsPersistentSetElseNull() {
        LettuceConnectionFactory factory = connectToRedis();
        StringRedisTemplate template = appRedisTemplate(factory);
        DeviceSyncStore store = new DeviceSyncStore(template, new MessageSyncProperties());

        String userId = "sync-it-" + UUID.randomUUID();
        String slotsKey = "im:sync:slots:" + userId;
        try {
            // 未登录过 → null → 调用方回退全扇出
            assertThat(store.knownSlots(userId)).isNull();
            // im-connect 登录写入后 → 精确到用过的槽
            template.opsForSet().add(slotsKey, "MOBILE", "WEB");
            assertThat(store.knownSlots(userId))
                    .containsExactlyInAnyOrder(DeviceGroup.MOBILE, DeviceGroup.WEB);
        } finally {
            template.delete(slotsKey);
            factory.destroy();
        }
    }

    private OfflineMessageRecord record(long messageId) {
        return OfflineMessageRecord.builder()
                .messageId(messageId).messageType(1000).payload("{\"code\":1000}").build();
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
