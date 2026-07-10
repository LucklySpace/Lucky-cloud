package com.xy.lucky.message.message;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.message.message.dispatch.MessageDispatchTask;
import com.xy.lucky.message.message.monitor.MessageMetricsRecorder;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.OfflineMessageService;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.message.status.MessageStatusService;
import com.xy.lucky.message.utils.RedisUtil;
import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.ArrayList;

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
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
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
                redisTemplate,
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
        verify(offlineMessageService).store(eq("u2"), any(OfflineMessageRecord.class));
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
        // 批量标记所有 broker 的 outbox 为 delivered；outbox 投递由 handleConfirm 按 outboxId 粒度管理。
        verify(outboxRecordService, never()).markDeliveredByMessageId(any());
    }

    @Test
    void checkPendingTimeoutTasksShouldHandleTimeoutTasksWithoutIteratorRemove() {
        ReflectionTestUtils.setField(orchestrator, "confirmTimeoutMs", 1000L);
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        MessageDispatchTask task = MessageDispatchTask.builder()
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

        ConcurrentMap<String, MessageDispatchTask> pendingTaskMap =
                (ConcurrentMap<String, MessageDispatchTask>) ReflectionTestUtils.getField(orchestrator, "pendingTaskMap");
        ConcurrentMap<String, Long> pendingTaskStartMap =
                (ConcurrentMap<String, Long>) ReflectionTestUtils.getField(orchestrator, "pendingTaskStartMap");
        assertThat(pendingTaskMap).isNotNull();
        assertThat(pendingTaskStartMap).isNotNull();
        pendingTaskMap.put("c1", task);
        pendingTaskStartMap.put("c1", System.currentTimeMillis() - 5000L);

        ReflectionTestUtils.invokeMethod(orchestrator, "checkPendingTimeoutTasks");

        assertThat(pendingTaskMap).doesNotContainKey("c1");
        assertThat(pendingTaskStartMap).doesNotContainKey("c1");
        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), eq("broker confirm timeout"));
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
