package com.xy.lucky.message.repository;

import com.xy.lucky.message.config.MessageArchiveProperties;
import com.xy.lucky.message.utils.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SendDedupStoreTest {

    @Mock
    private RedisUtil redisUtil;
    @Mock
    private MessageArchiveProperties archiveProperties;

    private SendDedupStore store;

    @BeforeEach
    void setUp() {
        store = new SendDedupStore(redisUtil, archiveProperties);
    }

    @Test
    void snapshotEncodeDecodeRoundTrip() {
        // 大雪花 Long 全字段
        SendDedupStore.Snapshot full = new SendDedupStore.Snapshot(123456789012345678L, 42L, 1700000000000L, 987654321L);
        assertThat(SendDedupStore.Snapshot.decode(full.encode())).isEqualTo(full);

        // 可空字段（messageTime/sessionId）也须无损往返
        SendDedupStore.Snapshot withNulls = new SendDedupStore.Snapshot(1L, 2L, null, null);
        assertThat(SendDedupStore.Snapshot.decode(withNulls.encode())).isEqualTo(withNulls);
    }

    @Test
    void reserveSetsWithWindowTtlAndReturnsTrueForNew() {
        when(archiveProperties.getDedupWindowSeconds()).thenReturn(600L);
        when(redisUtil.setIfAbsent(eq("im:msg:dedup:1001:tmp-1"), anyString(), eq(600L))).thenReturn(true);

        boolean reserved = store.reserve(1001L, "tmp-1", new SendDedupStore.Snapshot(5L, 6L, null, 7L));

        assertThat(reserved).isTrue();
    }

    @Test
    void reserveReturnsFalseOnDuplicate() {
        when(archiveProperties.getDedupWindowSeconds()).thenReturn(600L);
        when(redisUtil.setIfAbsent(anyString(), anyString(), anyLong())).thenReturn(false);

        assertThat(store.reserve(1L, "t", new SendDedupStore.Snapshot(1L, 1L, null, null))).isFalse();
    }

    @Test
    void findReturnsNullWhenAbsent() {
        when(redisUtil.get("im:msg:dedup:1:t")).thenReturn(null);

        assertThat(store.find(1L, "t")).isNull();
    }

    @Test
    void findDecodesStoredSnapshot() {
        SendDedupStore.Snapshot snap = new SendDedupStore.Snapshot(999L, 12L, 1700L, 34L);
        when(redisUtil.get("im:msg:dedup:1:t")).thenReturn(snap.encode());

        assertThat(store.find(1L, "t")).isEqualTo(snap);
    }
}
