package com.xy.lucky.message.message.offline;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.core.enums.IMDeviceType.DeviceGroup;
import com.xy.lucky.core.enums.SyncSlotsStoreMode;
import com.xy.lucky.message.config.MessageSyncProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeviceSyncStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ListOperations<String, String> listOps;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private org.springframework.data.redis.core.SetOperations<String, String> setOps;

    private MessageSyncProperties syncProperties;
    private DeviceSyncStore store;

    private static final OfflineMessageRecord RECORD = OfflineMessageRecord.builder()
            .messageId(123456789012345678L).messageType(1000).payload("{\"m\":1}").build();

    @BeforeEach
    void setUp() {
        syncProperties = new MessageSyncProperties();
        syncProperties.setTtlSeconds(604800L);
        store = new DeviceSyncStore(redisTemplate, syncProperties);
    }

    @Test
    void storeUsesPerSlotQueueKeyAndTtl() {
        when(redisTemplate.opsForList()).thenReturn(listOps);
        ArgumentCaptor<String> pushKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> expireKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);

        store.store("1001", DeviceGroup.MOBILE, RECORD);

        verify(listOps).leftPush(pushKey.capture(), any());
        verify(redisTemplate).expire(expireKey.capture(), ttl.capture());
        assertThat(pushKey.getValue()).isEqualTo("im:sync:q:1001:MOBILE");
        assertThat(expireKey.getValue()).isEqualTo("im:sync:q:1001:MOBILE");
        assertThat(ttl.getValue()).isEqualTo(Duration.ofSeconds(604800L));
    }

    @Test
    void differentSlotsMapToDifferentKeys() {
        when(redisTemplate.opsForList()).thenReturn(listOps);
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);

        store.store("7", DeviceGroup.MOBILE, RECORD);
        store.store("7", DeviceGroup.DESKTOP, RECORD);
        store.store("7", DeviceGroup.WEB, RECORD);

        verify(listOps, org.mockito.Mockito.times(3)).leftPush(keys.capture(), any());
        assertThat(keys.getAllValues())
                .containsExactly("im:sync:q:7:MOBILE", "im:sync:q:7:DESKTOP", "im:sync:q:7:WEB");
    }

    @Test
    void storeBatchFansEachItemToItsSlot() {
        when(redisTemplate.opsForList()).thenReturn(listOps);
        store.storeBatch(List.of(
                new DeviceSyncStore.DeviceSyncItem("1", DeviceGroup.MOBILE, RECORD),
                new DeviceSyncStore.DeviceSyncItem("2", DeviceGroup.WEB, RECORD)));

        verify(listOps, org.mockito.Mockito.times(2)).leftPush(any(), any());
    }

    @Test
    void pullExecutesScriptOnSlotKeyAndParsesRecords() {
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(List.of("{\"messageId\":123456789012345678,\"messageType\":1000,\"payload\":\"{}\"}"));

        List<OfflineMessageRecord> records = store.pull("1001", DeviceGroup.DESKTOP, 50);

        verify(redisTemplate).execute(any(RedisScript.class), keys.capture(), any());
        assertThat(keys.getValue()).isEqualTo(List.of("im:sync:q:1001:DESKTOP"));
        assertThat(records).hasSize(1);
        assertThat(records.get(0).messageId()).isEqualTo(123456789012345678L);
    }

    @Test
    void acknowledgeDeliveredExecutesAckOnSlotKey() {
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        store.acknowledgeDelivered("1001", DeviceGroup.MOBILE, "999");

        verify(redisTemplate).execute(any(RedisScript.class), keys.capture(), eq("999"));
        assertThat(keys.getValue()).isEqualTo(List.of("im:sync:q:1001:MOBILE"));
    }

    @Test
    void cursorReadsPerSlotAndDefaultsToZero() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("im:sync:cur:1001:WEB")).thenReturn(null).thenReturn("42");

        assertThat(store.cursor("1001", DeviceGroup.WEB)).isZero();
        assertThat(store.cursor("1001", DeviceGroup.WEB)).isEqualTo(42L);
    }

    @Test
    void advanceCursorExecutesMonotonicScriptWithTtl() {
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(88L);

        long result = store.advanceCursor("1001", DeviceGroup.DESKTOP, 88L);

        assertThat(result).isEqualTo(88L);
        verify(redisTemplate).execute(any(RedisScript.class), keys.capture(), eq("88"), eq("604800"));
        assertThat(keys.getValue()).isEqualTo(List.of("im:sync:cur:1001:DESKTOP"));
    }

    @Test
    void knownSlotsParsesSetMembersAndFiltersInvalid() {
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(setOps.members("im:sync:slots:1001")).thenReturn(java.util.Set.of("MOBILE", "WEB", "BOGUS"));

        assertThat(store.knownSlots("1001"))
                .containsExactlyInAnyOrder(DeviceGroup.MOBILE, DeviceGroup.WEB);
    }

    @Test
    void knownSlotsReturnsNullWhenEmptyOrBlank() {
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(setOps.members("im:sync:slots:1001")).thenReturn(java.util.Set.of());

        assertThat(store.knownSlots("1001")).isNull();
        assertThat(store.knownSlots("")).isNull();
    }

    @Test
    void knownSlotsHashOnlyReadsBucketAndSkipsLegacySet() {
        ReflectionTestUtils.setField(store, "slotsStoreMode", SyncSlotsStoreMode.HASH_ONLY);
        HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.get(RedisKeys.Sync.knownSlotsBucketKey("1001"), "1001")).thenReturn("MOBILE,DESKTOP");

        assertThat(store.knownSlots("1001"))
                .containsExactlyInAnyOrder(DeviceGroup.MOBILE, DeviceGroup.DESKTOP);
        // HASH_ONLY 不回退旧 SET
        verify(redisTemplate, never()).opsForSet();
    }

    @Test
    void knownSlotsDualFallsBackToLegacySetOnBucketMiss() {
        ReflectionTestUtils.setField(store, "slotsStoreMode", SyncSlotsStoreMode.DUAL);
        HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.get(RedisKeys.Sync.knownSlotsBucketKey("1001"), "1001")).thenReturn(null); // 桶 miss
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(setOps.members("im:sync:slots:1001")).thenReturn(java.util.Set.of("WEB"));

        assertThat(store.knownSlots("1001")).containsExactly(DeviceGroup.WEB);
    }

    @Test
    void blankUserOrNullGroupIsNoOp() {
        lenient().when(redisTemplate.opsForList()).thenReturn(listOps);

        store.store("", DeviceGroup.MOBILE, RECORD);
        store.store("1", null, RECORD);
        store.acknowledgeDelivered("", DeviceGroup.MOBILE, "1");
        assertThat(store.cursor("", DeviceGroup.MOBILE)).isZero();
        assertThat(store.advanceCursor("1", null, 5L)).isZero();

        verify(listOps, never()).leftPush(any(), any());
        verifyNoInteractions(valueOps);
    }
}
