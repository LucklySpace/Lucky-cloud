package com.xy.lucky.message.message;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.message.message.dispatch.MessageDispatchTask;
import com.xy.lucky.message.message.monitor.MessageMetricsRecorder;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.PendingOfflineMessage;
import com.xy.lucky.message.message.offline.OfflineMessageService;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.message.status.MessageStatusService;
import com.xy.lucky.message.utils.RedisUtil;
import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.ArrayList;

import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultMessageLifecycleOrchestratorTest {

    @Mock
    private RedisUtil redisUtil;
    @Mock
    private RabbitTemplateFactory rabbitTemplateFactory;
    @Mock
    private MessageStatusService messageStatusService;
    @Mock
    private OfflineMessageService offlineMessageService;
    @Mock
    private OutboxRecordService outboxRecordService;
    @Mock
    private MessageMetricsRecorder messageMetricsRecorder;
    private DefaultMessageLifecycleOrchestrator orchestrator;
    private ExecutorService messagePushExecutor;
    private ScheduledExecutorService scheduledExecutor;

    @BeforeEach
    void setUp() {
        messagePushExecutor = Executors.newSingleThreadExecutor();
        scheduledExecutor = Executors.newSingleThreadScheduledExecutor();
        orchestrator = new DefaultMessageLifecycleOrchestrator(
                redisUtil,
                rabbitTemplateFactory,
                messageStatusService,
                offlineMessageService,
                outboxRecordService,
                messageMetricsRecorder,
                messagePushExecutor,
                scheduledExecutor
        );
        ReflectionTestUtils.setField(orchestrator, "workerSize", 4);
        ReflectionTestUtils.setField(orchestrator, "queueCapacity", 100);
    }

    @AfterEach
    void tearDown() {
        messagePushExecutor.shutdownNow();
        scheduledExecutor.shutdownNow();
    }

    @Test
    void dispatchShouldStoreOfflineMessageWhenUserNotOnline() {
        IMRegisterUser onlineUser = new IMRegisterUser().setUserId("u1").setBrokerId("broker-1");
        when(redisUtil.batchGet(any())).thenReturn(Arrays.asList(onlineUser, null));

        orchestrator.dispatch(1, Map.of("k", "v"), List.of("u1", "u2"), "100", "5000");

        verify(messageStatusService).markPending(eq("100"), anyCollection());
        // 离线扇出改走批量入库（一次 storeBatch），逐条 store 不再被调用
        verify(offlineMessageService, never()).store(anyString(), any(OfflineMessageRecord.class));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PendingOfflineMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(offlineMessageService).storeBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        PendingOfflineMessage item = captor.getValue().getFirst();
        assertThat(item.userId()).isEqualTo("u2");
        assertThat(item.record().messageId()).isEqualTo(100L);
        // data 只序列化一次经 RawValue 嵌入，payload 结构与逐条构建完全一致；ids 仍为该收件人
        assertThat(item.record().payload())
                .contains("\"data\":{\"k\":\"v\"}")
                .contains("\"ids\":[\"u2\"]");
        assertThat(queuedTasks()).hasSize(1);
    }

    @Test
    void replayOfflineMessagesShouldEnqueueReplayTasks() {
        IMRegisterUser onlineUser = new IMRegisterUser().setUserId("u1").setBrokerId("broker-1");
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(onlineUser);
        when(offlineMessageService.pull("u1", 200)).thenReturn(List.of(
                new OfflineMessageRecord(11L, 1L, 1, "{}", "token-1"),
                new OfflineMessageRecord(12L, 2L, 1, "{}", "token-1")
        ));

        orchestrator.replayOfflineMessages("u1");

        assertThat(queuedTasks()).hasSize(2);
        verify(offlineMessageService, never()).ack(anyString(), anyList());
    }

    @Test
    void acknowledgeShouldDelegateToStatusService() {
        orchestrator.acknowledge("m1", "u1");

        verify(messageStatusService).acknowledge("m1", "u1");
        verify(offlineMessageService).acknowledgeDelivered("u1", "m1");
        // 群消息在多个 broker 各有 outbox 记录，单个用户 ACK 不能通过 markDeliveredByMessageId
        // 批量标记所有 broker 的 outbox 为 delivered；outbox 投递由 onConfirm 按 outboxId 粒度管理。
        verify(outboxRecordService, never()).markDeliveredByMessageId(any());
    }

    private MessageDispatchTask dispatchTask() {
        return MessageDispatchTask.builder()
                .correlationId("c1")
                .messageId("m1")
                .sessionId("5000")
                .outboxId(1L)
                .brokerId("broker-1")
                .userIds(List.of("u1"))
                .payload("{}")
                .attempt(0)
                .firstEnqueueAt(System.currentTimeMillis() - 5000L)
                .build();
    }

    /** confirm 迟迟不回来：由每条消息自己的 future 超时驱动重试，不再依赖定期扫描。 */
    @Test
    void confirmTimeoutSchedulesRetry() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        orchestrator.onConfirm(dispatchTask(), new CorrelationData("c1"), null,
                new java.util.concurrent.TimeoutException("timeout"));

        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), contains("broker confirm timeout"));
    }

    /** 无路由的消息 Broker 仍会 ack，必须按失败重试而不是标记已投递。 */
    @Test
    void unroutableMessageSchedulesRetryAndNeverMarksSent() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        CorrelationData cd = new CorrelationData("c1");
        cd.setReturned(new ReturnedMessage(
                new Message("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                312, "NO_ROUTE", "IM-SERVER", "broker-1"));

        orchestrator.onConfirm(dispatchTask(), cd, new CorrelationData.Confirm(true, null), null);

        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), eq("NO_ROUTE"));
        verify(outboxRecordService, never()).markSent(anyLong(), anyLong(), anyInt());
        verify(messageStatusService, never()).markDelivered(any(), any());
    }

    @Test
    void nackSchedulesRetry() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        orchestrator.onConfirm(dispatchTask(), new CorrelationData("c1"),
                new CorrelationData.Confirm(false, "queue full"), null);

        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), eq("queue full"));
    }

    @Test
    void ackMarksSentAndDelivered() {
        orchestrator.onConfirm(dispatchTask(), new CorrelationData("c1"),
                new CorrelationData.Confirm(true, null), null);

        verify(outboxRecordService).markSent(eq(1L), eq(5000L), eq(1));
        verify(messageStatusService).markDelivered(eq("m1"), eq(List.of("u1")));
    }

    @Test
    void recoverPendingOutboxShouldRequeueDurableRecords() {
        ImOutboxPo record = new ImOutboxPo()
                .setId(10L)
                .setMessageId(100L)
                .setRoutingKey("broker-1")
                .setPayload("{\"code\":1,\"ids\":[\"u1\",\"u2\"],\"data\":{\"k\":\"v\"}}")
                .setAttempts(1);
        when(outboxRecordService.recoverPending(anyLong(), anyInt())).thenReturn(List.of(record));

        ReflectionTestUtils.invokeMethod(orchestrator, "recoverPendingOutbox");

        List<MessageDispatchTask> tasks = queuedTasks();
        assertThat(tasks).hasSize(1);
        MessageDispatchTask task = tasks.getFirst();
        assertThat(task.messageId()).isEqualTo("100");
        assertThat(task.outboxId()).isEqualTo(10L);
        assertThat(task.userIds()).containsExactly("u1", "u2");
    }

    @Test
    void tasksInSameSessionShouldUseSameDispatchShard() {
        ReflectionTestUtils.invokeMethod(orchestrator, "offerDispatch", task("m1", "9000"));
        ReflectionTestUtils.invokeMethod(orchestrator, "offerDispatch", task("m2", "9000"));

        List<BlockingQueue<MessageDispatchTask>> queues = dispatchQueues();
        long nonEmptyQueues = queues.stream().filter(queue -> !queue.isEmpty()).count();
        assertThat(nonEmptyQueues).isEqualTo(1);
        assertThat(queuedTasks())
                .extracting(MessageDispatchTask::sessionId)
                .containsExactly("9000", "9000");
    }

    @Test
    void concurrentOfferHighVolumeShouldKeepAllTasksAndShardBySession() throws Exception {
        int workers = 16;
        int producers = 8;
        int perProducer = 5_000;
        int total = producers * perProducer;
        ReflectionTestUtils.setField(orchestrator, "workerSize", workers);
        ReflectionTestUtils.setField(orchestrator, "queueCapacity", total * 2);
        ReflectionTestUtils.setField(orchestrator, "offerTimeoutMs", 10L);
        ReflectionTestUtils.setField(orchestrator, "dispatchQueues", List.of());

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(producers);
        AtomicReference<Throwable> firstError = new AtomicReference<>();
        ExecutorService pool = Executors.newFixedThreadPool(producers);
        long t0 = System.nanoTime();
        try {
            for (int p = 0; p < producers; p++) {
                int producer = p;
                pool.execute(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perProducer; i++) {
                            String sessionId = String.valueOf(10_000 + i % 128);
                            ReflectionTestUtils.invokeMethod(orchestrator, "offerDispatch",
                                    task(String.valueOf((long) producer * perProducer + i + 1), sessionId));
                        }
                    } catch (Throwable e) {
                        firstError.compareAndSet(null, e);
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();

            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(firstError.get()).isNull();
        } finally {
            pool.shutdownNow();
        }

        List<BlockingQueue<MessageDispatchTask>> queues = dispatchQueues();
        int queued = queues.stream().mapToInt(BlockingQueue::size).sum();
        assertThat(queued).isEqualTo(total);

        Map<String, Integer> sessionShard = new java.util.HashMap<>();
        for (int shard = 0; shard < queues.size(); shard++) {
            for (MessageDispatchTask dispatchTask : queues.get(shard)) {
                Integer previous = sessionShard.putIfAbsent(dispatchTask.sessionId(), shard);
                assertThat(previous == null || previous == shard)
                        .as("session %s should stay on one shard", dispatchTask.sessionId())
                        .isTrue();
            }
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
        double offerTps = elapsedMs > 0 ? total * 1000.0 / elapsedMs : total;
        System.out.printf("[im-message 分发队列压测] producers=%d workers=%d tasks=%,d elapsed=%,dms offer≈%,.0f/s%n",
                producers, workers, total, elapsedMs, offerTps);
    }

    @Test
    void concurrentDispatchHotPathShouldCreateOutboxAndEnqueueFast() throws Exception {
        int workers = 16;
        int producers = 8;
        int perProducer = 2_000;
        int total = producers * perProducer;
        ReflectionTestUtils.setField(orchestrator, "workerSize", workers);
        ReflectionTestUtils.setField(orchestrator, "queueCapacity", total * 2);
        ReflectionTestUtils.setField(orchestrator, "offerTimeoutMs", 10L);
        ReflectionTestUtils.setField(orchestrator, "dispatchQueues", List.of());

        AtomicLong outboxId = new AtomicLong(1);
        when(redisUtil.get(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String userId = key.substring(IMConstant.USER_CACHE_PREFIX.length());
            return new IMRegisterUser().setUserId(userId).setBrokerId("broker-" + Math.floorMod(userId.hashCode(), 8));
        });
        when(outboxRecordService.createPending(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> outboxId.getAndIncrement());

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(producers);
        AtomicReference<Throwable> firstError = new AtomicReference<>();
        ExecutorService pool = Executors.newFixedThreadPool(producers);
        long t0 = System.nanoTime();
        try {
            for (int p = 0; p < producers; p++) {
                int producer = p;
                pool.execute(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perProducer; i++) {
                            String messageId = String.valueOf((long) producer * perProducer + i + 1);
                            String sessionId = String.valueOf(100_000 + i % 512);
                            orchestrator.dispatch(
                                    1000,
                                    Map.of("content", "hello", "seq", i),
                                    List.of("u" + producer + "-" + i),
                                    messageId,
                                    sessionId
                            );
                        }
                    } catch (Throwable e) {
                        firstError.compareAndSet(null, e);
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();

            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(firstError.get()).isNull();
        } finally {
            pool.shutdownNow();
        }

        int queued = dispatchQueues().stream().mapToInt(BlockingQueue::size).sum();
        assertThat(queued).isEqualTo(total);
        assertThat(outboxId.get()).isEqualTo(total + 1L);
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
        double dispatchTps = elapsedMs > 0 ? total * 1000.0 / elapsedMs : total;
        System.out.printf("[im-message dispatch热路径压测] producers=%d workers=%d messages=%,d elapsed=%,dms dispatch≈%,.0f/s%n",
                producers, workers, total, elapsedMs, dispatchTps);
    }

    @SuppressWarnings("unchecked")
    private List<BlockingQueue<MessageDispatchTask>> dispatchQueues() {
        Object queues = ReflectionTestUtils.getField(orchestrator, "dispatchQueues");
        assertThat(queues).isInstanceOf(List.class);
        return (List<BlockingQueue<MessageDispatchTask>>) queues;
    }

    private List<MessageDispatchTask> queuedTasks() {
        ReflectionTestUtils.invokeMethod(orchestrator, "ensureDispatchQueues");
        List<MessageDispatchTask> tasks = new ArrayList<>();
        for (BlockingQueue<MessageDispatchTask> queue : dispatchQueues()) {
            tasks.addAll(queue);
        }
        return tasks;
    }

    private MessageDispatchTask task(String messageId, String sessionId) {
        return MessageDispatchTask.builder()
                .correlationId(messageId + ":broker-1:test")
                .messageId(messageId)
                .sessionId(sessionId)
                .outboxId(1L)
                .brokerId("broker-1")
                .userIds(List.of("u1"))
                .payload("{}")
                .attempt(0)
                .firstEnqueueAt(System.currentTimeMillis())
                .build();
    }
}
