package com.xy.lucky.push.notify.channel.sms;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 投递 Worker 语义:成功 ACK / 暂时失败有界重试后死信 / 确定失败直接死信 / 过期弃投 / 解不开死信;纯函数退避。
 */
class SmsDeliveryWorkerTest {

    private static final RecordId ID = RecordId.of("7-0");
    private static final MapRecord<String, Object, Object> RECORD =
            StreamRecords.newRecord().in(SmsOutbox.STREAM_KEY).ofMap(Map.<Object, Object>of("tid", "task-9")).withId(ID);

    private SmsOutbox outbox;
    private SmsRouter router;
    private SmsSendLogRecorder recorder;
    private SmsChannelProperties props;
    private SmsDeliveryWorker worker;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        outbox = mock(SmsOutbox.class);
        router = mock(SmsRouter.class);
        recorder = mock(SmsSendLogRecorder.class);
        props = new SmsChannelProperties();
        props.setEnabled(true);
        props.getOutbox().setMaxAttempts(3);
        props.getOutbox().setRetryBackoff(Duration.ofMillis(1));
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> meter = mock(ObjectProvider.class);
        when(meter.getIfAvailable()).thenReturn(null);
        // 调度线程读一次即长阻塞(stop 时被中断),避免与测试线程的 stubbing/verify 并发触碰 mock
        when(outbox.read(any(), anyInt(), any())).thenAnswer(inv -> {
            Thread.sleep(10_000);
            return List.of();
        });
        worker = new SmsDeliveryWorker(outbox, router, props, recorder, meter);
    }

    /** 各用例 stub 完毕后再 start(),让 process 在 running=true 状态下被直接驱动。 */
    private void startWorker() {
        worker.start();
    }

    @AfterEach
    void tearDown() {
        worker.stop();
    }

    private SmsOutbox.Task task(long ageMillis, long ttlMillis) {
        long enqueued = System.currentTimeMillis() - ageMillis;
        return new SmsOutbox.Task(ID, "task-9", enqueued, enqueued + ttlMillis,
                new SmsOutbox.Payload("13800138000", "verify.code", "码 1", Map.of("code", "1")));
    }

    @Test
    void successAcksAndRecordsSent() throws Exception {
        when(outbox.decode(any())).thenReturn(task(0, 300_000));
        when(router.send(any(), any(), any(), any())).thenReturn("aliyun");
        startWorker();

        worker.process(RECORD);

        verify(router).send("13800138000", "verify.code", "码 1", Map.of("code", "1"));
        verify(recorder).sent("task-9", "aliyun", 1);
        verify(outbox).ack(ID);
        verify(outbox, never()).deadLetter(any(), any(), any());
    }

    @Test
    void transientFailureRetriesUpToMaxThenDeadLetters() throws Exception {
        when(outbox.decode(any())).thenReturn(task(0, 300_000));
        when(router.send(any(), any(), any(), any()))
                .thenThrow(new SmsProviderException("down"))
                .thenThrow(new SmsProviderException("down"))
                .thenReturn("tencent");
        startWorker();

        worker.process(RECORD);
        verify(router, times(3)).send(any(), any(), any(), any());
        verify(recorder).sent("task-9", "tencent", 3);
        verify(outbox).ack(ID);

        // 三轮全败 → 死信 + DEAD(transient)
        org.mockito.Mockito.reset(router, outbox, recorder);
        when(outbox.decode(any())).thenReturn(task(0, 300_000));
        when(router.send(any(), any(), any(), any())).thenThrow(new SmsProviderException("down"));
        worker.process(RECORD);
        verify(router, times(3)).send(any(), any(), any(), any());
        verify(recorder).terminal(eq("task-9"), eq(SmsSendStatus.DEAD), eq(3), eq("transient"), any());
        verify(outbox).deadLetter(eq("task-9"), eq("138****8000"), any());
        verify(outbox).ack(ID);
    }

    @Test
    void permanentFailureDeadLettersWithoutRetry() throws Exception {
        when(outbox.decode(any())).thenReturn(task(0, 300_000));
        when(router.send(any(), any(), any(), any()))
                .thenThrow(new SmsProviderException("HTTP 400", null, true));
        startWorker();

        worker.process(RECORD);

        verify(router, times(1)).send(any(), any(), any(), any());
        verify(recorder).terminal(eq("task-9"), eq(SmsSendStatus.DEAD), eq(1), eq("permanent"), any());
        verify(outbox).deadLetter(eq("task-9"), any(), any());
        verify(outbox).ack(ID);
    }

    @Test
    void expiredTaskIsDroppedWithoutSending() throws Exception {
        when(outbox.decode(any())).thenReturn(task(10_000, 5_000));
        startWorker();

        worker.process(RECORD);

        verify(router, never()).send(any(), any(), any(), any());
        verify(recorder).terminal(eq("task-9"), eq(SmsSendStatus.EXPIRED), eq(0), eq("expired"), any());
        verify(outbox).deadLetter(eq("task-9"), any(), any());
        verify(outbox).ack(ID);
    }

    @Test
    void undecodableTaskIsDeadLetteredNotRequeuedForever() throws Exception {
        when(outbox.decode(any())).thenThrow(new IllegalStateException("短信任务载荷解密失败"));
        startWorker();

        worker.process(RECORD);

        verify(router, never()).send(any(), any(), any(), any());
        verify(recorder).terminal(eq("task-9"), eq(SmsSendStatus.DEAD), eq(0), eq("undecodable"), any());
        verify(outbox).ack(ID);
    }

    @Test
    void backoffGrowsExponentiallyAndIsCapped() {
        Duration base = Duration.ofSeconds(5);
        assertThat(SmsDeliveryWorker.backoffFor(base, 1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(SmsDeliveryWorker.backoffFor(base, 2)).isEqualTo(Duration.ofSeconds(10));
        assertThat(SmsDeliveryWorker.backoffFor(base, 3)).isEqualTo(Duration.ofSeconds(20));
        // 位移封顶防溢出:第 100 轮也不会左移出 long
        assertThat(SmsDeliveryWorker.backoffFor(Duration.ofSeconds(1), 100)).isEqualTo(Duration.ofSeconds(1024));
    }

    @Test
    void maskPhoneKeepsHeadAndTailOnly() {
        assertThat(SmsSendLogRecorder.maskPhone("13800138000")).isEqualTo("138****8000");
        assertThat(SmsSendLogRecorder.maskPhone("+8613800138000")).isEqualTo("+86****8000");
        assertThat(SmsSendLogRecorder.maskPhone("123")).isEqualTo("***");
        assertThat(SmsSendLogRecorder.maskPhone(null)).isEqualTo("***");
    }
}
