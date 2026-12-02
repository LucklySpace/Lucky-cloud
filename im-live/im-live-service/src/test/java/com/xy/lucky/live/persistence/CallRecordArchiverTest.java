package com.xy.lucky.live.persistence;

import com.xy.lucky.rpc.api.database.call.ImCallRecordDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CDR 归档按 roomId 幂等：Redis SETNX 抢占归档权，命中已归档跳过落库；Redis 异常 fail-open。
 * 直接调包内 {@code doArchive} 同步断言（生产经 archive 异步提交，逻辑相同）。
 */
@ExtendWith(MockitoExtension.class)
class CallRecordArchiverTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private ImCallRecordDubboService callRecordDubboService;

    private CallRecordArchiver archiver;

    @BeforeEach
    void setUp() {
        archiver = new CallRecordArchiver(stringRedisTemplate);
        ReflectionTestUtils.setField(archiver, "callRecordDubboService", callRecordDubboService);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
    }

    private static CallSnapshot snapshot(String roomId) {
        LocalDateTime now = LocalDateTime.now();
        return new CallSnapshot(roomId, "livekit", (short) 1, "video", "10001",
                List.of("10001", "10002"), 2, now.minusMinutes(1), now, 60, (short) 0,
                List.of(new CallSnapshot.Participant("10001", now.minusMinutes(1), now, 60, "hangup"),
                        new CallSnapshot.Participant("10002", now.minusMinutes(1), now, 60, "hangup")));
    }

    /** 首次归档：SETNX 成功 → 落库；同 roomId 再归档：SETNX 失败 → 跳过（状态机 ENDED + 空房归档双入口去重）。 */
    @Test
    void duplicateRoomId_archivedOnce() {
        String key = CallRecordArchiver.ARCHIVED_KEY_PREFIX + "call-p2p-video-abc";
        when(valueOps.setIfAbsent(eq(key), anyString(), any(Duration.class))).thenReturn(true, false);

        archiver.doArchive(snapshot("call-p2p-video-abc"));
        archiver.doArchive(snapshot("call-p2p-video-abc"));

        verify(callRecordDubboService, times(1)).saveCallWithParticipants(any(), any());
    }

    /** 已被别的实例归档（多实例群通话各实例空房）：本实例 SETNX 失败直接跳过。 */
    @Test
    void alreadyArchivedElsewhere_skipsPersist() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        archiver.doArchive(snapshot("call-group-1-abc"));

        verify(callRecordDubboService, never()).saveCallWithParticipants(any(), any());
    }

    /** Redis 不可用 fail-open：宁可重复不可漏记。 */
    @Test
    void redisFailure_failsOpenAndPersists() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new IllegalStateException("redis down"));

        archiver.doArchive(snapshot("call-p2p-video-def"));

        verify(callRecordDubboService).saveCallWithParticipants(any(), any());
    }
}
