package com.xy.lucky.message.message;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.message.config.RouteRegistryCacheProperties;
import com.xy.lucky.message.message.dispatch.MessageDispatchTask;
import com.xy.lucky.message.message.monitor.MessageMetricsRecorder;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.OfflineMessageService;
import com.xy.lucky.message.message.offline.PendingOfflineMessage;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.mq.BrokerPublishResult;
import com.xy.lucky.message.mq.MessageBrokerPublisher;
import com.xy.lucky.message.push.OfflinePushTrigger;
import com.xy.lucky.message.routing.HrwShadowComparator;
import com.xy.lucky.message.utils.RedisUtil;
import com.xy.lucky.utils.json.JacksonUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultMessageLifecycleOrchestratorTest {

    @Mock
    private RedisUtil redisUtil;
    @Mock
    private MessageBrokerPublisher messageBrokerPublisher;
    @Mock
    private OfflineMessageService offlineMessageService;
    @Mock
    private OutboxRecordService outboxRecordService;
    @Mock
    private MessageMetricsRecorder messageMetricsRecorder;
    @Mock
    private OfflinePushTrigger offlinePushTrigger;
    private DefaultMessageLifecycleOrchestrator orchestrator;
    private RouteRegistryReader routeRegistryReader;
    private ExecutorService messagePushExecutor;
    private ScheduledExecutorService scheduledExecutor;

    @BeforeEach
    void setUp() {
        messagePushExecutor = Executors.newSingleThreadExecutor();
        scheduledExecutor = Executors.newSingleThreadScheduledExecutor();
        // 缓存关闭：读取器直穿 mock Redis，保留「每次读打到 mock」的既有断言语义（缓存命中逻辑另在 RouteRegistryReaderTest 覆盖）
        RouteRegistryCacheProperties routeCacheProps = new RouteRegistryCacheProperties();
        routeCacheProps.setEnabled(false);
        routeRegistryReader = new RouteRegistryReader(redisUtil, routeCacheProps);
        orchestrator = new DefaultMessageLifecycleOrchestrator(
                messageBrokerPublisher,
                offlineMessageService,
                outboxRecordService,
                messageMetricsRecorder,
                messagePushExecutor,
                scheduledExecutor,
                Runnable::run,
                offlinePushTrigger,
                routeRegistryReader
        );
        ReflectionTestUtils.setField(orchestrator, "workerSize", 4);
        ReflectionTestUtils.setField(orchestrator, "queueCapacity", 100);
        lenient().when(messageBrokerPublisher.connectDownlinkDestination(anyString()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(messageBrokerPublisher.transport()).thenReturn("test");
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

    /**
     * Phase 1 影子对账钩子:装配比对器时,resolveRoutingPlan 对每个目标用户按其权威 broker 集合调用一次
     * record(在线用户带 broker 集,离线用户带空集);且比对不改变原有投递(离线仍入库)。
     */
    @Test
    void dispatchInvokesShadowComparatorPerUserWhenPresent() {
        HrwShadowComparator comparator = mock(HrwShadowComparator.class);
        ReflectionTestUtils.setField(orchestrator, "hrwShadowComparator", comparator);
        IMRegisterUser onlineUser = new IMRegisterUser().setUserId("u1").setBrokerId("broker-1");
        when(redisUtil.batchGet(any())).thenReturn(Arrays.asList(onlineUser, null));

        orchestrator.dispatch(1, Map.of("k", "v"), List.of("u1", "u2"), "100", "5000");

        verify(comparator).record("u1", java.util.Set.of("broker-1"));
        verify(comparator).record("u2", java.util.Set.of());
        // 对账为纯打点:离线用户 u2 仍照常入离线库,投递行为不变
        verify(offlineMessageService).storeBatch(any());
    }

    /**
     * 跨节点多端：同一用户的手机连 broker-1、电脑连 broker-2，消息必须同时投到两个节点，
     * 否则只有一个端能实时收到（用户级 brokerId 是单值，后登录端会覆盖先登录端）。
     */
    @Test
    void dispatchShouldFanOutToAllBrokersOfMultiDeviceUser() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", "broker-1", "1"));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "windows", "broker-2", "1"));
        IMRegisterUser multiDevice = new IMRegisterUser()
                .setUserId("u1")
                .setBrokerId("broker-2") // 最后登录端覆盖后的值，不足以代表全部在线端
                .setDrivers(drivers);
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(multiDevice);

        orchestrator.dispatch(1, Map.of("k", "v"), List.of("u1"), "100", "5000");

        // 两个节点各一条投递任务，且都不落离线库
        verify(offlineMessageService, never()).storeBatch(any());
        List<MessageDispatchTask> tasks = queuedTasks();
        assertThat(tasks).hasSize(2);
        assertThat(tasks).extracting(MessageDispatchTask::brokerId)
                .containsExactlyInAnyOrder("broker-1", "broker-2");
    }

    // ==================== 已登录设备 ====================

    @Test
    void queryOnlineDevicesShouldListEachGroupAndMarkCurrent() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", "broker-1", "100"));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-2", "200"));
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(
                new IMRegisterUser().setUserId("u1").setDrivers(drivers));

        List<IMOnlineDevice> devices = orchestrator.queryOnlineDevices("u1", "mac");

        // 登录时间倒序：mac(200) 在 android(100) 前
        assertThat(devices).extracting(IMOnlineDevice::deviceType).containsExactly("mac", "android");
        assertThat(devices).extracting(IMOnlineDevice::deviceGroup).containsExactly("DESKTOP", "MOBILE");
        // 「本机」按 deviceType 判定
        assertThat(devices.get(0).current()).isTrue();
        assertThat(devices.get(1).current()).isFalse();
    }

    /** 灰度期老注册表记录没有 loginTime：必须排在最后而不是被丢掉，否则老连接会凭空消失。 */
    @Test
    void queryOnlineDevicesShouldKeepLegacyRecordsWithoutLoginTime() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", "broker-1", null));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-2", "200"));
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(
                new IMRegisterUser().setUserId("u1").setDrivers(drivers));

        List<IMOnlineDevice> devices = orchestrator.queryOnlineDevices("u1", null);

        assertThat(devices).extracting(IMOnlineDevice::deviceType).containsExactly("mac", "android");
        assertThat(devices.get(1).loginTime()).isNull();
        assertThat(devices).extracting(IMOnlineDevice::current).containsOnly(false);
    }

    @Test
    void queryOnlineDevicesShouldReturnEmptyWhenOffline() {
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(null);
        assertThat(orchestrator.queryOnlineDevices("u1", "mac")).isEmpty();
    }

    /**
     * 踢出必须广播到该用户**所有** broker：目标 channel 只在其中一个节点上，
     * 只发「注册表里那个 broker」在多节点下会踢空。其余节点收到后找不到该组连接即空操作。
     */
    @Test
    void forceLogoutDeviceShouldBroadcastToAllBrokersWithDeviceType() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", "broker-1", "100"));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-2", "200"));
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(
                new IMRegisterUser().setUserId("u1").setDrivers(drivers));

        orchestrator.forceLogoutDevice("u1", "mac");

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> destination = ArgumentCaptor.forClass(String.class);
        verify(messageBrokerPublisher, times(2))
                .publish(destination.capture(), eq("u1"), payload.capture());
        assertThat(destination.getAllValues()).containsExactlyInAnyOrder("broker-1", "broker-2");
        // payload 必须带 deviceType，否则 connect 侧的 removeChannel 不知道踢哪个端
        assertThat(payload.getValue()).contains("\"deviceType\":\"mac\"");
        assertThat(payload.getValue()).contains(String.valueOf(IMessageType.FORCE_LOGOUT.getCode()));
    }

    @Test
    void forceLogoutDeviceShouldDoNothingWhenUserOffline() {
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(null);
        orchestrator.forceLogoutDevice("u1", "mac");
        verify(messageBrokerPublisher, never()).publish(anyString(), anyString(), anyString());
    }

    /** 旧数据兼容：driver 未携带 brokerId 时，回退到用户级 brokerId（单端语义，与改造前一致）。 */
    @Test
    void dispatchShouldFallbackToUserLevelBrokerForLegacyRecord() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", null, "1"));
        IMRegisterUser legacy = new IMRegisterUser()
                .setUserId("u1")
                .setBrokerId("broker-1")
                .setDrivers(drivers);
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(legacy);

        orchestrator.dispatch(1, Map.of("k", "v"), List.of("u1"), "100", "5000");

        List<MessageDispatchTask> tasks = queuedTasks();
        assertThat(tasks).hasSize(1);
        assertThat(tasks.getFirst().brokerId()).isEqualTo("broker-1");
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
        // 补投成功入 outbox 后须释放 DB claim，消除 5min claim 过期后的重复下发窗口
        verify(offlineMessageService).ack(eq("u1"), anyList());
    }

    /** Redis 兜底是非破坏 pull；满批时不能继续翻页，否则会在一次重连里重复下发同一批。 */
    @Test
    void replayRedisFallbackFullBatchShouldStopAfterOnePull() {
        IMRegisterUser onlineUser = new IMRegisterUser().setUserId("u1").setBrokerId("broker-1");
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(onlineUser);
        List<OfflineMessageRecord> redisRecords = java.util.stream.LongStream.rangeClosed(1, 200)
                .mapToObj(id -> OfflineMessageRecord.builder()
                        .messageId(id).messageType(1).payload("{}").build())
                .toList();
        when(offlineMessageService.pull("u1", 200)).thenReturn(redisRecords);

        orchestrator.replayOfflineMessages("u1");

        verify(offlineMessageService, times(1)).pull("u1", 200);
        assertThat(queuedTasks()).hasSize(200);
    }

    @Test
    void acknowledgeShouldRemoveFromOfflineQueue() {
        orchestrator.acknowledge("m1", "u1");

        verify(offlineMessageService).acknowledgeDelivered("u1", "m1");
        // 送达确认(A 档)：客户端 ACK 把该 messageId 仍处 SENT 的 outbox 记录推进到 DELIVERED
        verify(outboxRecordService).markDeliveredByMessageId("m1");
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

        orchestrator.onConfirm(dispatchTask(), null, new java.util.concurrent.TimeoutException("timeout"));

        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), contains("broker confirm timeout"));
    }

    /**
     * 无路由(NO_ROUTE)=接收方当前离线/无可路由队列：直接转离线 + DLX 终态，
     * 不再走 broker 重试(否则对离线用户重复投递、且把老消息推后重发打乱时序)，也绝不误标已投递。
     */
    @Test
    void unroutableMessageGoesOfflineAndNeverRetriesOrMarksSent() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        orchestrator.onConfirm(dispatchTask(), BrokerPublishResult.unroutable("NO_ROUTE"), null);

        // 先离线落库、后置 DLX：顺序颠倒会在落库失败时丢消息
        InOrder inOrder = inOrder(offlineMessageService, outboxRecordService);
        inOrder.verify(offlineMessageService).storeBatch(anyList());
        inOrder.verify(outboxRecordService).markDlx(eq(1L), eq(5000L), eq(1), eq("NO_ROUTE"));
        verify(outboxRecordService, never()).markPendingForRetry(anyLong(), anyLong(), anyInt(), anyLong(), anyString());
        verify(outboxRecordService, never()).markSent(anyLong(), anyLong(), anyInt());
    }

    /** 离线兜底落库抛异常时不得置 DLX 终态：outbox 记录保持 PENDING 供 recoverPendingOutbox 补投，不丢消息。 */
    @Test
    void offlineFallbackStoreFailureKeepsOutboxRecoverable() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        doThrow(new IllegalStateException("redis down")).when(offlineMessageService).storeBatch(anyList());

        orchestrator.onConfirm(dispatchTask(), BrokerPublishResult.unroutable("NO_ROUTE"), null);

        verify(outboxRecordService, never()).markDlx(anyLong(), anyLong(), anyInt(), anyString());
        verify(offlinePushTrigger, never()).onOffline(any(), any(), any(), any());
    }

    /**
     * 群消息单 broker 任务的信封是 ids=[u1..uN]；重试耗尽转离线时必须逐用户重建 ids=[userId] 的载荷，
     * 否则各用户回放时都拿到全量 ids、投递侧再按 ids 扇出 → N² 回放。
     */
    @Test
    void retryExhaustedSplitsMultiUserPayloadPerUserBeforeOfflineStore() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 0);
        String payload = JacksonUtils.toJSONString(new com.xy.lucky.core.model.IMessageWrap<Object>()
                .setCode(IMessageType.GROUP_MESSAGE.getCode())
                .setData(Map.of("k", "v"))
                .setIds(List.of("u1", "u2", "u3")));
        MessageDispatchTask task = dispatchTask().toBuilder().userIds(List.of("u1", "u2", "u3")).payload(payload).build();

        orchestrator.onConfirm(task, BrokerPublishResult.retryableFailure("queue full"), null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PendingOfflineMessage>> captor = ArgumentCaptor.forClass(List.class);
        InOrder inOrder = inOrder(offlineMessageService, outboxRecordService);
        inOrder.verify(offlineMessageService).storeBatch(captor.capture());
        inOrder.verify(outboxRecordService).markDlx(eq(1L), eq(5000L), eq(1), eq("queue full"));
        List<PendingOfflineMessage> items = captor.getValue();
        assertThat(items).extracting(PendingOfflineMessage::userId).containsExactly("u1", "u2", "u3");
        for (PendingOfflineMessage item : items) {
            assertThat(item.record().messageId()).isNull(); // "m1" 非数字 → 防御性 null，与既有 storeOfflineMessage 口径一致
            assertThat(item.record().payload())
                    .contains("\"ids\":[\"" + item.userId() + "\"]")
                    .contains("\"data\":{\"k\":\"v\"}")
                    .doesNotContain("\"u" + (item.userId().equals("u1") ? "2" : "1") + "\"");
        }
    }

    /**
     * NO_ROUTE 反馈路由已陈旧（缓存指向失效/换过的节点）：编排器必须失效该用户的进程内路由缓存，
     * 下一条即回 Redis 取新路由，避免在 TTL 窗口内持续误投旧节点。
     */
    @Test
    void unroutableInvalidatesCachedRouteForTargetUsers() {
        RouteRegistryReader mockReader = org.mockito.Mockito.mock(RouteRegistryReader.class);
        DefaultMessageLifecycleOrchestrator local = new DefaultMessageLifecycleOrchestrator(
                messageBrokerPublisher, offlineMessageService, outboxRecordService,
                messageMetricsRecorder, messagePushExecutor, scheduledExecutor,
                Runnable::run, offlinePushTrigger, mockReader);
        ReflectionTestUtils.setField(local, "maxRetry", 3);

        local.onConfirm(dispatchTask(), BrokerPublishResult.unroutable("NO_ROUTE"), null);

        verify(mockReader).invalidate("u1");
    }

    @Test
    void nackSchedulesRetry() {
        ReflectionTestUtils.setField(orchestrator, "maxRetry", 3);
        ReflectionTestUtils.setField(orchestrator, "retryDelayMs", 100L);

        orchestrator.onConfirm(dispatchTask(), BrokerPublishResult.retryableFailure("queue full"), null);

        verify(outboxRecordService).markPendingForRetry(eq(1L), eq(5000L), eq(1), anyLong(), eq("queue full"));
    }

    @Test
    void ackMarksSent() {
        orchestrator.onConfirm(dispatchTask(), BrokerPublishResult.ok(), null);

        verify(outboxRecordService).markSent(1L, 5000L, 1);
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
        // 原子领取成功才会投递
        when(outboxRecordService.claimForRecovery(eq(10L), isNull(), anyLong(), anyLong())).thenReturn(true);

        ReflectionTestUtils.invokeMethod(orchestrator, "recoverPendingOutbox");

        List<MessageDispatchTask> tasks = queuedTasks();
        assertThat(tasks).hasSize(1);
        MessageDispatchTask task = tasks.getFirst();
        assertThat(task.messageId()).isEqualTo("100");
        assertThat(task.outboxId()).isEqualTo(10L);
        assertThat(task.userIds()).containsExactly("u1", "u2");
        // 治「多实例重复投递」：领取补投记录用 DB 侧原子领取(条件更新)，并发只有一个实例能领到、其余跳过。
        verify(outboxRecordService).claimForRecovery(eq(10L), isNull(), anyLong(), anyLong());
    }

    /** 原子领取失败(记录已被其它实例领取)时，本实例必须跳过、绝不重复投递。 */
    @Test
    void recoverPendingOutboxSkipsRecordsClaimedByOtherInstances() {
        ImOutboxPo record = new ImOutboxPo()
                .setId(10L)
                .setMessageId(100L)
                .setRoutingKey("broker-1")
                .setPayload("{\"code\":1,\"ids\":[\"u1\"],\"data\":{\"k\":\"v\"}}")
                .setAttempts(1);
        when(outboxRecordService.recoverPending(anyLong(), anyInt())).thenReturn(List.of(record));
        when(outboxRecordService.claimForRecovery(eq(10L), isNull(), anyLong(), anyLong())).thenReturn(false);

        ReflectionTestUtils.invokeMethod(orchestrator, "recoverPendingOutbox");

        assertThat(queuedTasks()).isEmpty();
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

    // ==================== per-device 去双写 + 精准扣槽（每用户 per-device XOR per-user） ====================

    @Test
    void routeWritesPerUserNotDeviceWhenPerDeviceDisabled() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        // syncProperties 默认关 → 退化为纯 per-user，行为零变化

        ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                List.of("1"), List.of("1"), java.util.Map.of(),
                "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

        verify(deviceSyncStore, never()).storeBatch(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PendingOfflineMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(offlineMessageService).storeBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        verify(offlinePushTrigger).onOffline(eq(List.of("1")), eq(1000), any(), eq("9001"));
    }

    @Test
    void unknownSlotUsersProduceNoDeviceFanOut() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        var props = new com.xy.lucky.message.config.MessageSyncProperties();
        props.getPerDevice().setEnabled(true);
        // knownSlots 默认返回 null（两用户从未登录）→ 不再回退全 3 组，落 per-user（守卫「删全组回退」）
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", props);

        ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                List.of("1", "2"), List.of("1", "2"), java.util.Map.of(),
                "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

        verify(deviceSyncStore, never()).storeBatch(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PendingOfflineMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(offlineMessageService).storeBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
    }

    @Test
    void knownSlotUserFansOnlyKnownSlotsAndSkipsPerUser() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        var props = new com.xy.lucky.message.config.MessageSyncProperties();
        props.getPerDevice().setEnabled(true);
        // 用户 "1" 只用过 MOBILE → 精确扇出 1 条（而非全 3 槽）
        when(deviceSyncStore.knownSlots("1"))
                .thenReturn(java.util.EnumSet.of(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE));
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", props);

        ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                List.of("1"), List.of("1"), java.util.Map.of(),
                "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

        var captor = ArgumentCaptor.forClass(List.class);
        verify(deviceSyncStore).storeBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        var item = (com.xy.lucky.message.message.offline.DeviceSyncStore.DeviceSyncItem) captor.getValue().getFirst();
        assertThat(item.group()).isEqualTo(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE);
        assertThat(item.record().payload()).contains("\"targetDeviceGroup\":\"MOBILE\"");
        // 关键：known-slot 用户不再双写 per-user
        verify(offlineMessageService, never()).storeBatch(any());
        // 完全离线仍要 PUSH 唤醒
        verify(offlinePushTrigger).onOffline(eq(List.of("1")), eq(1000), any(), eq("9001"));
    }

    @Test
    void fanOutSkipsOnlineSlotsAndQueuesOnlyOfflineOnes() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        var props = new com.xy.lucky.message.config.MessageSyncProperties();
        props.getPerDevice().setEnabled(true);
        // 用户 "1" 有 MOBILE+DESKTOP，其中 MOBILE 此刻在线（部分在线→不在 offlineUsers）→ 只给离线的 DESKTOP 入队
        when(deviceSyncStore.knownSlots("1")).thenReturn(java.util.EnumSet.of(
                com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE,
                com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.DESKTOP));
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", props);

        ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                List.of("1"), List.of(),
                java.util.Map.of("1", java.util.Set.of(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE)),
                "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

        var captor = ArgumentCaptor.forClass(List.class);
        verify(deviceSyncStore).storeBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        var item = (com.xy.lucky.message.message.offline.DeviceSyncStore.DeviceSyncItem) captor.getValue().getFirst();
        assertThat(item.group()).isEqualTo(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.DESKTOP);
        // 部分在线 → 既不双写 per-user、也不 PUSH 唤醒
        verify(offlineMessageService, never()).storeBatch(any());
        verify(offlinePushTrigger, never()).onOffline(any(), any(), any(), any());
    }

    @Test
    void partiallyOnlineUnknownSlotUserStoresNothing() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        var props = new com.xy.lucky.message.config.MessageSyncProperties();
        props.getPerDevice().setEnabled(true);
        // 无已知槽 + 部分在线（不在 offlineUsers）→ 在线端已实时收，离线端未知不投（best-effort）
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", props);

        ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                List.of("1"), List.of(),
                java.util.Map.of("1", java.util.Set.of(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE)),
                "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

        verify(deviceSyncStore, never()).storeBatch(any());
        verify(offlineMessageService, never()).storeBatch(any());
        verify(offlinePushTrigger, never()).onOffline(any(), any(), any(), any());
    }

    @Test
    void replayOfflineMessagesAlsoDrainsOnlineDeviceSlotsAsSafetyNet() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        var props = new com.xy.lucky.message.config.MessageSyncProperties();
        props.getPerDevice().setEnabled(true);
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", props);
        // per-user 库空
        lenient().when(offlineMessageService.pull(eq("u1"), anyInt())).thenReturn(List.of());
        // 该用户在线端为 MOBILE（drivers key = DeviceGroup 名）
        var user = new IMRegisterUser().setUserId("u1").setBrokerId("broker-1")
                .setDrivers(java.util.Map.of("MOBILE",
                        new IMRegisterUser.Driver("dev", "android", "broker-1", "0")));
        when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + "u1")).thenReturn(user);
        // per-device MOBILE 槽有 1 条待补
        when(deviceSyncStore.pull(eq("u1"),
                eq(com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE), anyInt()))
                .thenReturn(List.of(OfflineMessageRecord.builder()
                        .messageId(9001L).messageType(1000)
                        .payload("{\"targetDeviceGroup\":\"MOBILE\"}").build()));

        // 客户端漏传 deviceType，只调 per-user 补投入口 → 安全网仍按在线设备组排空 per-device 槽
        orchestrator.replayOfflineMessages("u1");

        List<MessageDispatchTask> tasks = queuedTasks();
        assertThat(tasks).hasSize(1);
        assertThat(tasks.getFirst().payload()).contains("\"targetDeviceGroup\":\"MOBILE\"");
    }

    @Test
    void acknowledgeForDeviceRemovesFromMappedSlot() {
        var deviceSyncStore = org.mockito.Mockito.mock(
                com.xy.lucky.message.message.offline.DeviceSyncStore.class);
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);

        // deviceType "mac" → DeviceGroup.DESKTOP
        orchestrator.acknowledgeForDevice("9001", "u1", "mac");

        verify(deviceSyncStore).acknowledgeDelivered("u1",
                com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.DESKTOP, "9001");
        // 同时把该设备槽同步水位推进到已 ACK 的 messageId（雪花）
        verify(deviceSyncStore).advanceCursor("u1",
                com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.DESKTOP, 9001L);
    }

    /**
     * <b>开关打开的端到端联调</b>（真实 Redis，{@code RUN_REDIS_IT=true} 才跑）：
     * 用真实编排器 + 真实 {@link com.xy.lucky.message.message.offline.DeviceSyncStore} 走通
     * 精确扇出（只 MOBILE）→ payload 烘入 targetDeviceGroup → 重连按槽推（下行 payload 带定向）
     * → per-device ACK 队列自清 + 同步水位推进。这是灰度前「本地把开关打开跑一遍」的可复现验证。
     */
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void perDeviceSwitchOnEndToEndAgainstRealRedis() {
        org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory factory = itRedisFactory();
        org.springframework.data.redis.core.StringRedisTemplate template =
                new org.springframework.data.redis.core.StringRedisTemplate(factory);
        template.afterPropertiesSet();

        // —— 打开 per-device 开关，注入真实 Redis 的 DeviceSyncStore ——
        var syncProps = new com.xy.lucky.message.config.MessageSyncProperties();
        syncProps.getPerDevice().setEnabled(true);
        var deviceSyncStore = new com.xy.lucky.message.message.offline.DeviceSyncStore(template, syncProps);
        ReflectionTestUtils.setField(orchestrator, "deviceSyncStore", deviceSyncStore);
        ReflectionTestUtils.setField(orchestrator, "syncProperties", syncProps);

        String userId = "e2e-" + java.util.UUID.randomUUID();
        var mobile = com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.MOBILE;
        var desktop = com.xy.lucky.core.enums.IMDeviceType.DeviceGroup.DESKTOP;
        try {
            // 1) 该用户只用过 MOBILE（im-connect 登录会写这个集合）
            template.opsForSet().add("im:sync:slots:" + userId, "MOBILE");

            // 2) 离线时发一条 → 精确扇出：只落 MOBILE 队列，且 payload 烘入 targetDeviceGroup；known-slot 不双写 per-user
            ReflectionTestUtils.invokeMethod(orchestrator, "routeOfflineTargets",
                    List.of(userId), List.of(userId), java.util.Map.of(),
                    "9001", 1000, new tools.jackson.databind.util.RawValue("{\"m\":1}"), Map.of("m", 1));

            var mobileQueue = deviceSyncStore.pull(userId, mobile, 10);
            assertThat(mobileQueue).hasSize(1);
            assertThat(mobileQueue.getFirst().payload()).contains("\"targetDeviceGroup\":\"MOBILE\"");
            assertThat(deviceSyncStore.pull(userId, desktop, 10)).isEmpty(); // 精确：未扇到 DESKTOP
            verify(offlineMessageService, never()).storeBatch(any());        // 去双写：known-slot 不落 per-user

            // 3) 该端重连 → replayForDevice 把队列「按槽推」下去（下行 payload 带 targetDeviceGroup）
            when(redisUtil.get(IMConstant.USER_CACHE_PREFIX + userId))
                    .thenReturn(new IMRegisterUser().setUserId(userId).setBrokerId("broker-1"));
            orchestrator.replayForDevice(userId, "android"); // android → MOBILE

            List<MessageDispatchTask> tasks = queuedTasks();
            assertThat(tasks).hasSize(1);
            assertThat(tasks.getFirst().payload()).contains("\"targetDeviceGroup\":\"MOBILE\"");

            // 4) 客户端 per-device ACK → 队列自清 + 同步水位推进到 messageId
            orchestrator.acknowledgeForDevice("9001", userId, "android");
            assertThat(deviceSyncStore.pull(userId, mobile, 10)).isEmpty();
            assertThat(deviceSyncStore.cursor(userId, mobile)).isEqualTo(9001L);
        } finally {
            template.delete(List.of(
                    "im:sync:q:" + userId + ":MOBILE",
                    "im:sync:cur:" + userId + ":MOBILE",
                    "im:sync:slots:" + userId));
            factory.destroy();
        }
    }

    private org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory itRedisFactory() {
        String host = System.getenv().getOrDefault("REDIS_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("REDIS_PORT", "6379"));
        var config = new org.springframework.data.redis.connection.RedisStandaloneConfiguration(host, port);
        String password = System.getenv("REDIS_PASSWORD");
        if (password != null && !password.isBlank()) {
            config.setPassword(org.springframework.data.redis.connection.RedisPassword.of(password));
        }
        var factory = new org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }
}
