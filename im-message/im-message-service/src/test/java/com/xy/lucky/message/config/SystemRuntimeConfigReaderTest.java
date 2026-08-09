package com.xy.lucky.message.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 校验消息类开关迁到业务库 im_config 后的读取契约：
 * reader 读快照 {@code im:config:all}，value 是<b>裸串</b>（如 {@code "true"} / {@code "500"}），
 * 不再是管理库 {@code sys_config} 的行包装 JSON。这是迁移最易踩坑处，用测试锁死。
 */
class SystemRuntimeConfigReaderTest {

    @SuppressWarnings("unchecked")
    private SystemRuntimeConfigReader readerReturning(String key, Object value) {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hash = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hash);
        when(hash.get(eq(SystemRuntimeConfigReader.CONFIG_HASH), eq(key))).thenReturn(value);
        return new SystemRuntimeConfigReader(redis);
    }

    @Test
    void readsBareStringFromImConfigSnapshot() {
        // 键必须指向业务库快照，而非管理库 im:system:config:all
        assertEquals("im:config:all", SystemRuntimeConfigReader.CONFIG_HASH);

        // 裸串 "false"：若仍按 JSON 解包 root.get("value") 会取不到值而回退默认 true，
        // 该断言即锁死「不解 JSON、直接按 boolean 解析」契约。
        assertFalse(readerReturning("im.message.image.enabled", "false")
                .getBoolean("im.message.image.enabled", true));

        // 裸串数字直接 parseInt
        assertEquals(1000, readerReturning("im.message.max-length", "1000")
                .getInt("im.message.max-length", 500));
    }

    @Test
    void fallsBackToDefaultWhenKeyMissing() {
        assertTrue(readerReturning("im.message.recall.enabled", null)
                .getBoolean("im.message.recall.enabled", true));
        assertEquals(120, readerReturning("message.recall.timeout-sec", null)
                .getInt("message.recall.timeout-sec", 120));
    }
}
