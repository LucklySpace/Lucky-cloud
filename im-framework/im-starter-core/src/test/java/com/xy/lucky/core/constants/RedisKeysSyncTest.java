package com.xy.lucky.core.constants;

import com.xy.lucky.core.enums.SyncSlotsStoreMode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 锁定「已知设备槽」分桶键公式（跨服务不变量：im-connect 写、im-message 读必须落同一桶）与
 * {@link SyncSlotsStoreMode} 三档灰度的读写判定。
 */
class RedisKeysSyncTest {

    @Test
    void bucketKeyIsStableUsesFloorModAndStringHashCode() {
        // 前缀 + floorMod(String.hashCode, N)：JLS 恒定 → 跨 JVM 一致；写读两侧同源
        String key = RedisKeys.Sync.knownSlotsBucketKey("1001");
        int expected = Math.floorMod("1001".hashCode(), RedisKeys.Sync.KNOWN_SLOTS_BUCKET_COUNT);
        assertThat(key).isEqualTo("im:sync:slots:bucket:" + expected);
        // 幂等/稳定
        assertThat(RedisKeys.Sync.knownSlotsBucketKey("1001")).isEqualTo(key);
        // floorMod 保非负（hashCode 可能为负）：桶下标恒在 [0, N)
        for (String uid : new String[]{"1", "999999999999999999", "abc", "-1"}) {
            int idx = Integer.parseInt(RedisKeys.Sync.knownSlotsBucketKey(uid).substring("im:sync:slots:bucket:".length()));
            assertThat(idx).isGreaterThanOrEqualTo(0).isLessThan(RedisKeys.Sync.KNOWN_SLOTS_BUCKET_COUNT);
        }
        // 桶前缀是旧 SET 前缀的子命名空间但不冲突（旧键 uid 段不会是字面 "bucket"，uid 为数值雪花）
        assertThat(RedisKeys.Sync.KNOWN_SLOTS_BUCKET_PREFIX).startsWith(RedisKeys.Sync.KNOWN_SLOTS_PREFIX);
    }

    @Test
    void storeModeFlagsMatchGrayPhases() {
        // SET_ONLY：只旧 SET
        assertThat(SyncSlotsStoreMode.SET_ONLY.writesLegacy()).isTrue();
        assertThat(SyncSlotsStoreMode.SET_ONLY.writesHash()).isFalse();
        assertThat(SyncSlotsStoreMode.SET_ONLY.readsHash()).isFalse();
        // DUAL：双写；读先桶后旧 SET 回退
        assertThat(SyncSlotsStoreMode.DUAL.writesLegacy()).isTrue();
        assertThat(SyncSlotsStoreMode.DUAL.writesHash()).isTrue();
        assertThat(SyncSlotsStoreMode.DUAL.readsHash()).isTrue();
        assertThat(SyncSlotsStoreMode.DUAL.fallbackToLegacy()).isTrue();
        // HASH_ONLY：只桶，读不回退
        assertThat(SyncSlotsStoreMode.HASH_ONLY.writesLegacy()).isFalse();
        assertThat(SyncSlotsStoreMode.HASH_ONLY.writesHash()).isTrue();
        assertThat(SyncSlotsStoreMode.HASH_ONLY.readsHash()).isTrue();
        assertThat(SyncSlotsStoreMode.HASH_ONLY.fallbackToLegacy()).isFalse();
    }
}
