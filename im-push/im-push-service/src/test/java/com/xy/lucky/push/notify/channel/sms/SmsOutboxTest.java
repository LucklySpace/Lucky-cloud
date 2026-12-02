package com.xy.lucky.push.notify.channel.sms;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * outbox 载荷编解码:加密入队后 Redis 中无明文,解码还原;换密钥解不开抛 IllegalStateException(→ 死信而非重投)。
 */
class SmsOutboxTest {

    private StringRedisTemplate redis;
    private StreamOperations<String, Object, Object> streamOps;
    private SmsChannelProperties props;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        streamOps = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(streamOps);
        when(streamOps.add(any(MapRecord.class))).thenReturn(RecordId.of("1-0"));
        props = new SmsChannelProperties();
        props.setEnabled(true);
        props.getOutbox().setCryptoKey("test-key");
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<io.micrometer.core.instrument.MeterRegistry> noMeter() {
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(null);
        return p;
    }

    private SmsOutbox outbox() {
        return new SmsOutbox(redis, props, noMeter());
    }

    @SuppressWarnings("unchecked")
    private MapRecord<String, Object, Object> captureAdded() {
        ArgumentCaptor<MapRecord<String, Object, Object>> captor = ArgumentCaptor.forClass(MapRecord.class);
        verify(streamOps).add(captor.capture());
        return captor.getValue();
    }

    @Test
    void encryptedRoundTripKeepsNoPlaintextInRedis() {
        SmsOutbox outbox = outbox();
        SmsOutbox.Payload payload = new SmsOutbox.Payload("13800138000", "verify.code", "码 654321",
                Map.of("code", "654321", "minutes", "5"));

        String taskId = SmsOutbox.newTaskId();
        outbox.enqueue(taskId, payload, Duration.ofMinutes(5));

        MapRecord<String, Object, Object> added = captureAdded();
        assertThat(added.getStream()).isEqualTo(SmsOutbox.STREAM_KEY);
        String stored = added.getValue().values().stream().map(String::valueOf).reduce("", String::concat);
        assertThat(stored).contains(taskId).doesNotContain("13800138000").doesNotContain("654321");

        SmsOutbox.Task task = outbox.decode(withId(added));
        assertThat(task.taskId()).isEqualTo(taskId);
        assertThat(task.payload()).isEqualTo(payload);
        assertThat(task.expiresAtMillis() - task.enqueuedAtMillis()).isEqualTo(Duration.ofMinutes(5).toMillis());
    }

    @Test
    void plaintextModeWhenCryptoDisabled() {
        props.getOutbox().setCryptoEnabled(false);
        props.getOutbox().setCryptoKey(null);
        SmsOutbox outbox = outbox();

        outbox.enqueue(SmsOutbox.newTaskId(), new SmsOutbox.Payload("13800138000", "t", "hi", Map.of()), Duration.ofMinutes(1));

        MapRecord<String, Object, Object> added = captureAdded();
        assertThat(String.valueOf(added.getValue().get("p"))).contains("13800138000");
        assertThat(outbox.decode(withId(added)).payload().text()).isEqualTo("hi");
    }

    @Test
    void wrongKeyMakesTaskUndecodable() {
        SmsOutbox writer = outbox();
        writer.enqueue(SmsOutbox.newTaskId(), new SmsOutbox.Payload("13800138000", "t", "hi", Map.of()), Duration.ofMinutes(1));
        MapRecord<String, Object, Object> added = captureAdded();

        props.getOutbox().setCryptoKey("rotated-key");
        assertThatThrownBy(() -> outbox().decode(withId(added)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("解密失败");
    }

    @Test
    void initFailsFastWhenEnabledWithCryptoButNoKey() {
        props.getOutbox().setCryptoKey(" ");
        assertThatThrownBy(() -> outbox().init())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("crypto-key");
    }

    /** 模拟 XREAD 出来的记录（带 RecordId）。 */
    private static MapRecord<String, Object, Object> withId(MapRecord<String, Object, Object> added) {
        Map<Object, Object> copy = new HashMap<>(added.getValue());
        return StreamRecords.newRecord().in(SmsOutbox.STREAM_KEY).ofMap(copy).withId(RecordId.of("1-0"));
    }
}
