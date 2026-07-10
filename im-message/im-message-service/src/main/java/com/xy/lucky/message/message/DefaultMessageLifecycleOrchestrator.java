package com.xy.lucky.message.message;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.message.message.dispatch.LightweightTimeWheel;
import com.xy.lucky.message.message.dispatch.MessageDispatchTask;
import com.xy.lucky.message.message.monitor.MessageMetricsRecorder;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.OfflineMessageService;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.message.status.MessageStatusService;
import com.xy.lucky.message.utils.RedisUtil;
import com.xy.lucky.mq.rabbit.core.RabbitTemplateFactory;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 默认消息生命周期编排器。
 * 统一承接消息实时分发、在线推送、离线存储补发、状态同步确认、重试失败处理。
 */
@Slf4j
@Component
public class DefaultMessageLifecycleOrchestrator implements MessageLifecycleOrchestrator {

    private static final String OUTBOX_MARK_KEY_PREFIX = "im:outbox:delivered:";
    private static final int OFFLINE_REPLAY_BATCH_SIZE = 200;
    private static final String QUEUE_FULL_REASON = "dispatch queue full";

    private final RedisUtil redisUtil;
    private final RabbitTemplateFactory rabbitTemplateFactory;
    private final MessageStatusService messageStatusService;
    private final OfflineMessageService offlineMessageService;
    private final OutboxRecordService outboxRecordService;
    private final MessageMetricsRecorder messageMetricsRecorder;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ExecutorService messagePushExecutor;
    private final ScheduledExecutorService scheduledExecutor;

    private volatile List<BlockingQueue<MessageDispatchTask>> dispatchQueues = List.of();
    private final Map<String, MessageDispatchTask> pendingTaskMap = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong notificationSeq = new java.util.concurrent.atomic.AtomicLong();
    private final Map<String, Long> pendingTaskStartMap = new ConcurrentHashMap<>();

    @Value("${lucky.im.message.dispatch.max-retry:3}")
    private int maxRetry;

    @Value("${lucky.im.message.dispatch.retry-delay-ms:1000}")
    private long retryDelayMs;

    @Value("${lucky.im.message.dispatch.worker-size:4}")
    private int workerSize;

    @Value("${lucky.im.message.dispatch.queue-capacity:10000}")
    private int queueCapacity;

    @Value("${lucky.im.message.dispatch.retry-wheel.tick-ms:100}")
    private long retryWheelTickMs;

    @Value("${lucky.im.message.dispatch.retry-wheel.slots:512}")
    private int retryWheelSlots;

    @Value("${lucky.im.message.dispatch.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

    @Value("${lucky.im.message.dispatch.confirm-timeout-check-interval-ms:1000}")
    private long confirmTimeoutCheckIntervalMs;

    @Value("${lucky.im.message.dispatch.connection-count-refresh-interval-seconds:60}")
    private long connectionCountRefreshIntervalSeconds;
    @Value("${lucky.im.message.dispatch.connection-count-scan-enabled:false}")
    private boolean connectionCountScanEnabled;

    @Value("${lucky.im.message.dispatch.outbox-recovery-enabled:true}")
    private boolean outboxRecoveryEnabled;

    @Value("${lucky.im.message.dispatch.outbox-recovery-limit:500}")
    private int outboxRecoveryLimit;

    @Value("${lucky.im.message.dispatch.outbox-recovery-interval-ms:30000}")
    private long outboxRecoveryIntervalMs;

    /**
     * 补投“陈旧”阈值：仅补投 nextTryTime 早于 now-该值 的记录。
     * 保证只捞起内存重试已丢失(如崩溃)的真正卡住记录，避开在途/正在内存重试的记录，
     * 应显著大于一次完整重试窗口(maxRetry * retryDelay + confirm 超时)。
     */
    @Value("${lucky.im.message.dispatch.outbox-recovery-stale-ms:60000}")
    private long outboxRecoveryStaleMs;

    private RabbitTemplate rabbitTemplate;
    private LightweightTimeWheel retryTimeWheel;

    public DefaultMessageLifecycleOrchestrator(
            RedisUtil redisUtil,
            RabbitTemplateFactory rabbitTemplateFactory,
            MessageStatusService messageStatusService,
            OfflineMessageService offlineMessageService,
            OutboxRecordService outboxRecordService,
            MessageMetricsRecorder messageMetricsRecorder,
            RedisTemplate<String, Object> redisTemplate,
            @Qualifier("messagePushExecutor") ExecutorService messagePushExecutor,
            @Qualifier("scheduledExecutor") ScheduledExecutorService scheduledExecutor) {
        this.redisUtil = redisUtil;
        this.rabbitTemplateFactory = rabbitTemplateFactory;
        this.messageStatusService = messageStatusService;
        this.offlineMessageService = offlineMessageService;
        this.outboxRecordService = outboxRecordService;
        this.messageMetricsRecorder = messageMetricsRecorder;
        this.redisTemplate = redisTemplate;
        this.messagePushExecutor = messagePushExecutor;
        this.scheduledExecutor = scheduledExecutor;
    }

    /**
     * 初始化分发器，构建 MQ 模板并启动任务消费循环。
     */
    @PostConstruct
    public void init() {
        int size = Math.max(1, workerSize);
        int capacity = Math.max(1000, queueCapacity);
        dispatchQueues = createDispatchQueues(size, capacity);
        rabbitTemplate = rabbitTemplateFactory.createRabbitTemplate(this::handleConfirm, this::handleReturn);
        messageMetricsRecorder.bindDispatchBacklogSupplier(this::dispatchBacklog);
        retryTimeWheel = new LightweightTimeWheel(retryWheelTickMs, retryWheelSlots, scheduledExecutor, messagePushExecutor);
        retryTimeWheel.start();
        if (connectionCountScanEnabled && connectionCountRefreshIntervalSeconds > 0) {
            long refreshSeconds = Math.max(10L, connectionCountRefreshIntervalSeconds);
            scheduledExecutor.scheduleWithFixedDelay(this::refreshConnectionCount, 0, refreshSeconds, TimeUnit.SECONDS);
        } else {
            log.info("在线连接数 SCAN 统计已禁用: enabled={}, intervalSeconds={}",
                    connectionCountScanEnabled, connectionCountRefreshIntervalSeconds);
        }
        scheduledExecutor.scheduleWithFixedDelay(this::checkPendingTimeoutTasks,
                Math.max(500L, confirmTimeoutCheckIntervalMs),
                Math.max(500L, confirmTimeoutCheckIntervalMs),
                TimeUnit.MILLISECONDS);
        for (int i = 0; i < size; i++) {
            final int workerIndex = i;
            messagePushExecutor.execute(() -> dispatchLoop(workerIndex));
        }
        if (outboxRecoveryEnabled) {
            // 周期性补投：一次性只在启动补投会漏掉运行期卡住的记录；配合 nextTryTime 陈旧过滤后周期执行是安全的
            long recoveryInterval = Math.max(1000L, outboxRecoveryIntervalMs);
            scheduledExecutor.scheduleWithFixedDelay(this::recoverPendingOutbox,
                    2000L, recoveryInterval, TimeUnit.MILLISECONDS);
        }
        log.info("消息生命周期编排器启动完成: workerSize={}, queueCapacity={}, maxRetry={}, retryDelayMs={}, retryWheelTickMs={}, retryWheelSlots={}",
                size, capacity, maxRetry, retryDelayMs, retryWheelTickMs, retryWheelSlots);
    }

    /**
     * 关闭编排器时主动停止时间轮，确保线程和任务可回收。
     */
    @PreDestroy
    public void destroy() {
        if (retryTimeWheel != null) {
            retryTimeWheel.stop();
        }
    }

    /**
     * 将业务消息按在线状态拆分并发送。
     *
     * @param messageType   消息类型编码
     * @param payload       原始业务消息体
     * @param targetUserIds 目标用户集合
     * @param messageId     全局消息 ID
     */
    @Override
    public void dispatch(Integer messageType, Object payload, Collection<String> targetUserIds, String messageId, String sessionId) {
        if (CollectionUtils.isEmpty(targetUserIds) || !StringUtils.hasText(messageId)) {
            return;
        }
        List<String> deduplicatedUserIds = normalizeTargetUsers(targetUserIds);
        if (CollectionUtils.isEmpty(deduplicatedUserIds)) {
            return;
        }
        messageStatusService.markPending(messageId, deduplicatedUserIds);
        RoutingPlan plan = resolveRoutingPlan(deduplicatedUserIds);
        for (Map.Entry<String, List<String>> entry : plan.onlineBrokerUsers.entrySet()) {
            enqueueOnlineDispatch(messageType, payload, messageId, sessionId, entry.getKey(), entry.getValue());
        }
        for (String offlineUserId : plan.offlineUsers) {
            storeOfflineMessage(offlineUserId, messageId, messageType, buildPayload(messageType, payload, List.of(offlineUserId)));
        }
    }

    /**
     * 实时推送一条控制类消息给单个用户，复用在线路由解析但绕过 outbox / 状态追踪 / 离线存储。
     * 与 {@link #dispatch} 不同，这里不要求数值型 messageId，适合 requestId 关联的即时回执。
     */
    @Override
    public void pushRealtimeToUser(Integer code, Object data, String userId) {
        if (code == null || !StringUtils.hasText(userId)) {
            return;
        }
        RoutingPlan plan = resolveRoutingPlan(List.of(userId));
        if (plan.onlineBrokerUsers.isEmpty()) {
            log.debug("用户 {} 不在线，跳过实时控制消息推送: code={}", userId, code);
            return;
        }
        for (Map.Entry<String, List<String>> entry : plan.onlineBrokerUsers.entrySet()) {
            String payload = buildPayload(code, data, entry.getValue());
            try {
                rabbitTemplate.convertAndSend(IMConstant.MQ_EXCHANGE_NAME, entry.getKey(), payload);
            } catch (Exception e) {
                log.warn("实时控制消息推送失败: code={}, userId={}, broker={}, err={}",
                        code, userId, entry.getKey(), e.getMessage());
            }
        }
    }

    @Override
    public void deliverNotification(Integer code, Object event, String recipientId, boolean persist) {
        if (code == null || !StringUtils.hasText(recipientId)) {
            return;
        }
        RoutingPlan plan = resolveRoutingPlan(List.of(recipientId));
        if (!plan.onlineBrokerUsers.isEmpty()) {
            // 在线：逐 broker 直推
            for (Map.Entry<String, List<String>> entry : plan.onlineBrokerUsers.entrySet()) {
                String payload = buildPayload(code, event, entry.getValue());
                try {
                    rabbitTemplate.convertAndSend(IMConstant.MQ_EXCHANGE_NAME, entry.getKey(), payload);
                } catch (Exception e) {
                    log.warn("通知实时推送失败: code={}, userId={}, broker={}, err={}",
                            code, recipientId, entry.getKey(), e.getMessage());
                }
            }
        } else if (persist) {
            // 离线且需持久化：落离线库，重连后由 replayOfflineMessages 补投；不持久化则丢弃（尽力而为）
            String payload = buildPayload(code, event, List.of(recipientId));
            storeOfflineMessage(recipientId, String.valueOf(nextNotificationId()), code, payload);
        }
    }

    /** 通知离线补投 ID：毫秒时间戳 + 本地序列，可解析为 Long 且与真实消息 ID 空间错开。 */
    private long nextNotificationId() {
        return (System.currentTimeMillis() << 20) | (notificationSeq.incrementAndGet() & 0xFFFFF);
    }

    /**
     * 记录客户端 ACK，驱动消息状态从投递完成推进到已确认。
     *
     * @param messageId 消息 ID
     * @param userId    用户 ID
     */
    @Override
    public void acknowledge(String messageId, String userId) {
        if (!StringUtils.hasText(messageId) || !StringUtils.hasText(userId)) {
            return;
        }
        messageStatusService.acknowledge(messageId, userId);
        offlineMessageService.acknowledgeDelivered(userId, messageId);
        // 群消息有多个 broker 的 outbox 记录，不能在单个用户 ACK 时
        // 通过 markDeliveredByMessageId 批量标记所有 broker 的 outbox 为 delivered。
        // outbox 的投递追踪由 handleConfirm → markSent 按单个 outboxId 粒度管理，
        // 此处仅更新用户维度的消息状态即可。
    }

    /**
     * 按用户重放离线消息，在用户重新上线后补发。
     *
     * @param userId 用户 ID
     */
    @Override
    public void replayOfflineMessages(String userId) {
        if (!StringUtils.hasText(userId)) {
            return;
        }
        IMRegisterUser onlineUser = getOnlineUser(userId);
        if (onlineUser == null || !StringUtils.hasText(onlineUser.getBrokerId())) {
            return;
        }
        List<OfflineMessageRecord> records = offlineMessageService.pull(userId, OFFLINE_REPLAY_BATCH_SIZE);
        for (OfflineMessageRecord record : records) {
            // 离线记录不带 sessionId → 传 null，outbox 层按 messageId 兜底分片
            enqueueDispatch(String.valueOf(record.messageId()), null, onlineUser.getBrokerId(), List.of(userId), record.payload(), 0, System.currentTimeMillis());
        }
    }

    private void dispatchLoop(int workerIndex) {
        BlockingQueue<MessageDispatchTask> queue = queueForWorker(workerIndex);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                MessageDispatchTask task = queue.poll(1, TimeUnit.SECONDS);
                if (task == null) {
                    continue;
                }
                send(task);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.error("消息分发循环异常", e);
            }
        }
    }

    private void send(MessageDispatchTask task) {
        pendingTaskMap.put(task.correlationId(), task);
        pendingTaskStartMap.put(task.correlationId(), System.currentTimeMillis());
        try {
            rabbitTemplate.convertAndSend(IMConstant.MQ_EXCHANGE_NAME, task.brokerId(), task.payload(),
                    new CorrelationData(task.correlationId()));
        } catch (Exception e) {
            pendingTaskMap.remove(task.correlationId());
            pendingTaskStartMap.remove(task.correlationId());
            scheduleRetry(task, e.getMessage());
        }
    }

    private void handleConfirm(CorrelationData correlationData, boolean ack, String cause) {
        String correlationId = correlationData == null ? null : correlationData.getId();
        if (!StringUtils.hasText(correlationId)) {
            return;
        }
        MessageDispatchTask task = pendingTaskMap.remove(correlationId);
        pendingTaskStartMap.remove(correlationId);
        if (task == null) {
            return;
        }
        if (ack) {
            outboxRecordService.markSent(task.outboxId(), shardKeyOf(task), task.attempt() + 1);
            messageStatusService.markDelivered(task.messageId(), task.userIds());
            messageMetricsRecorder.onDispatchSuccess(java.time.Duration.ofMillis(System.currentTimeMillis() - task.firstEnqueueAt()));
            return;
        }
        scheduleRetry(task, cause);
    }

    private void handleReturn(ReturnedMessage returnedMessage) {
        if (returnedMessage == null || returnedMessage.getMessage() == null) {
            return;
        }
        String correlationId = Optional.ofNullable(returnedMessage.getMessage().getMessageProperties())
                .map(properties -> properties.getCorrelationId())
                .map(Object::toString)
                .orElse(null);
        if (!StringUtils.hasText(correlationId)) {
            return;
        }
        MessageDispatchTask task = pendingTaskMap.remove(correlationId);
        pendingTaskStartMap.remove(correlationId);
        if (task == null) {
            return;
        }
        scheduleRetry(task, returnedMessage.getReplyText());
    }

    private void scheduleRetry(MessageDispatchTask task, String reason) {
        if (task.attempt() + 1 > maxRetry) {
            messageStatusService.markFailed(task.messageId(), task.userIds(), reason);
            outboxRecordService.markDlx(task.outboxId(), shardKeyOf(task), task.attempt() + 1, reason);
            messageMetricsRecorder.onDispatchFailed(java.time.Duration.ofMillis(System.currentTimeMillis() - task.firstEnqueueAt()));
            storeOfflinePayloadForUsers(task.userIds(), task.messageId(), task.payload());
            return;
        }
        MessageDispatchTask nextTask = task.toBuilder()
                .attempt(task.attempt() + 1)
                .build();
        long delay = retryDelayMs * Math.max(1, nextTask.attempt());
        outboxRecordService.markPendingForRetry(task.outboxId(), shardKeyOf(task), nextTask.attempt(), System.currentTimeMillis() + delay, reason);
        messageMetricsRecorder.onDispatchRetry();
        scheduleRetryTask(nextTask, delay);
    }

    /**
     * 优先通过时间轮调度重试任务；若异常则自动回退到线程池定时调度。
     */
    private void scheduleRetryTask(MessageDispatchTask task, long delay) {
        if (retryTimeWheel == null) {
            scheduledExecutor.schedule(() -> offerDispatch(task), delay, TimeUnit.MILLISECONDS);
            return;
        }
        try {
            retryTimeWheel.schedule(() -> offerDispatch(task), delay);
        } catch (Exception e) {
            log.warn("时间轮调度失败，回退线程池调度: messageId={}, delayMs={}", task.messageId(), delay, e);
            scheduledExecutor.schedule(() -> offerDispatch(task), delay, TimeUnit.MILLISECONDS);
        }
    }

    private void offerDispatch(MessageDispatchTask task) {
        BlockingQueue<MessageDispatchTask> queue = queueForTask(task);
        boolean offered = queue.offer(task);
        if (!offered) {
            scheduleRetry(task, QUEUE_FULL_REASON);
        }
    }

    /**
     * 归一化目标用户集合：过滤空值并去重，保证后续路由与状态更新输入稳定。
     */
    private List<String> normalizeTargetUsers(Collection<String> targetUserIds) {
        return targetUserIds.stream()
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    /**
     * 构建发送给 connect 节点的标准消息载荷。
     */
    private String buildPayload(Integer messageType, Object payload, List<String> userIds) {
        IMessageWrap<Object> wrapper = new IMessageWrap<>()
                .setCode(messageType)
                .setData(payload)
                .setIds(userIds);
        return JacksonUtils.toJSONString(wrapper);
    }

    /**
     * 在线用户分发入口：负责组装 payload 并入队。
     */
    private void enqueueOnlineDispatch(Integer messageType, Object payload, String messageId, String sessionId, String brokerId, List<String> userIds) {
        String payloadJson = buildPayload(messageType, payload, userIds);
        enqueueDispatch(messageId, sessionId, brokerId, userIds, payloadJson, 0, System.currentTimeMillis());
    }

    /**
     * 统一创建 Outbox 记录并生成分发任务，避免 dispatch/replay 逻辑重复。
     */
    private void enqueueDispatch(String messageId, String sessionId, String brokerId, List<String> userIds, String payload, int attempt, long firstEnqueueAt) {
        Long outboxId = outboxRecordService.createPending(
                messageId,
                sessionId,
                payload,
                IMConstant.MQ_EXCHANGE_NAME,
                brokerId
        );
        MessageDispatchTask task = MessageDispatchTask.builder()
                .correlationId(buildCorrelationId(messageId, brokerId))
                .messageId(messageId)
                .sessionId(sessionId)
                .outboxId(outboxId)
                .brokerId(brokerId)
                .userIds(userIds)
                .payload(payload)
                .attempt(attempt)
                .firstEnqueueAt(firstEnqueueAt)
                .build();
        offerDispatch(task);
        messageMetricsRecorder.onDispatchCreated();
    }

    private List<BlockingQueue<MessageDispatchTask>> createDispatchQueues(int workers, int totalCapacity) {
        int queueCount = Math.max(1, workers);
        int perQueueCapacity = Math.max(1, (int) Math.ceil((double) totalCapacity / queueCount));
        List<BlockingQueue<MessageDispatchTask>> queues = new ArrayList<>(queueCount);
        for (int i = 0; i < queueCount; i++) {
            queues.add(new LinkedBlockingQueue<>(perQueueCapacity));
        }
        return List.copyOf(queues);
    }

    private BlockingQueue<MessageDispatchTask> queueForWorker(int workerIndex) {
        List<BlockingQueue<MessageDispatchTask>> queues = ensureDispatchQueues();
        return queues.get(Math.floorMod(workerIndex, queues.size()));
    }

    private BlockingQueue<MessageDispatchTask> queueForTask(MessageDispatchTask task) {
        List<BlockingQueue<MessageDispatchTask>> queues = ensureDispatchQueues();
        String affinityKey = StringUtils.hasText(task.sessionId()) ? task.sessionId() : task.messageId();
        if (!StringUtils.hasText(affinityKey)) {
            affinityKey = task.correlationId();
        }
        int index = Math.floorMod(affinityKey.hashCode(), queues.size());
        return queues.get(index);
    }

    private List<BlockingQueue<MessageDispatchTask>> ensureDispatchQueues() {
        List<BlockingQueue<MessageDispatchTask>> queues = dispatchQueues;
        if (!queues.isEmpty()) {
            return queues;
        }
        synchronized (this) {
            if (dispatchQueues.isEmpty()) {
                dispatchQueues = createDispatchQueues(Math.max(1, workerSize), Math.max(1000, queueCapacity));
            }
            return dispatchQueues;
        }
    }

    private int dispatchBacklog() {
        int total = 0;
        for (BlockingQueue<MessageDispatchTask> queue : ensureDispatchQueues()) {
            total += queue.size();
        }
        return total;
    }

    private void recoverPendingOutbox() {
        try {
            // 只补投 nextTryTime 已“陈旧”的记录：避免与在途投递 / 正在内存重试的记录竞争造成重复投递。
            // correlationId 每次发送都带随机 UUID（唯一），无法据此判在途，故以 nextTryTime 时效为准。
            // 过滤/排序下沉到 DB（命中 (status, next_try_time) 复合索引），大表下高效且公平（老记录先补）。
            long now = System.currentTimeMillis();
            long dueBefore = now - Math.max(1000L, outboxRecoveryStaleMs);
            List<ImOutboxPo> records = outboxRecordService.recoverPending(dueBefore, outboxRecoveryLimit);
            if (CollectionUtils.isEmpty(records)) {
                return;
            }
            int recovered = 0;
            for (ImOutboxPo record : records) {
                if (record == null || record.getId() == null || record.getMessageId() == null
                        || !StringUtils.hasText(record.getRoutingKey()) || record.getPayload() == null) {
                    continue;
                }
                String payload = payloadToString(record.getPayload());
                List<String> userIds = extractUserIds(payload);
                MessageDispatchTask task = MessageDispatchTask.builder()
                        .correlationId(buildCorrelationId(String.valueOf(record.getMessageId()), record.getRoutingKey()))
                        .messageId(String.valueOf(record.getMessageId()))
                        .sessionId(record.getShardKey() == null ? null : String.valueOf(record.getShardKey()))
                        .outboxId(record.getId())
                        .brokerId(record.getRoutingKey())
                        .userIds(userIds)
                        .payload(payload)
                        .attempt(Math.max(0, Optional.ofNullable(record.getAttempts()).orElse(0)))
                        .firstEnqueueAt(now)
                        .build();
                offerDispatch(task);
                recovered++;
            }
            log.info("恢复待投递 outbox 完成: scanned={}, recovered={}", records.size(), recovered);
        } catch (Exception e) {
            log.error("恢复待投递 outbox 失败", e);
        }
    }

    private String payloadToString(Object payload) {
        if (payload instanceof String text) {
            return text;
        }
        return JacksonUtils.toJSONString(payload);
    }

    private List<String> extractUserIds(String payload) {
        try {
            IMessageWrap<?> wrapper = JacksonUtils.parseObject(payload, IMessageWrap.class);
            if (wrapper == null || CollectionUtils.isEmpty(wrapper.getIds())) {
                return List.of();
            }
            return wrapper.getIds().stream()
                    .map(String::valueOf)
                    .filter(StringUtils::hasText)
                    .distinct()
                    .toList();
        } catch (Exception e) {
            log.warn("恢复 outbox 时解析目标用户失败: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * 将离线用户消息落库到 Redis，供后续上线补发。
     */
    private void storeOfflineMessage(String userId, String messageId, Integer messageType, String payload) {
        offlineMessageService.store(userId, OfflineMessageRecord.builder()
                .messageId(messageId != null ? Long.valueOf(messageId) : null)
                .messageType(messageType)
                .payload(payload)
                .build());
    }

    /**
     * 在重试耗尽后，按用户维度降级为离线消息存储。
     */
    private void storeOfflinePayloadForUsers(List<String> userIds, String messageId, String payload) {
        for (String userId : userIds) {
            storeOfflineMessage(userId, messageId, null, payload);
        }
    }

    private IMRegisterUser getOnlineUser(String userId) {
        Object data = redisUtil.get(IMConstant.USER_CACHE_PREFIX + userId);
        if (data == null) {
            return null;
        }
        if (data instanceof IMRegisterUser user) {
            return user;
        }
        return JacksonUtils.parseObject(data, IMRegisterUser.class);
    }

    private String buildCorrelationId(String messageId, String brokerId) {
        return messageId + ":" + brokerId + ":" + UUID.randomUUID();
    }

    /**
     * outbox 分片键：与 {@code createPending} 落库口径一致——会话消息用 sessionId，否则回退 messageId。
     * 供 markSent/markPendingForRetry/markDlx 按 id+shard_key 精确路由到单一分片。
     */
    private Long shardKeyOf(MessageDispatchTask task) {
        Long s = parseLongOrNull(task.sessionId());
        return s != null ? s : parseLongOrNull(task.messageId());
    }

    private Long parseLongOrNull(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void refreshConnectionCount() {
        int count = countOnlineConnectionsByScan();
        messageMetricsRecorder.setOnlineConnectionCount(count);
    }

    private int countOnlineConnectionsByScan() {
        String pattern = IMConstant.USER_CACHE_PREFIX + "*";
        Integer count = redisTemplate.execute((RedisCallback<Integer>) connection -> {
            int total = 0;
            ScanOptions options = ScanOptions.scanOptions()
                    .match(pattern)
                    .count(1000)
                    .build();
            try (Cursor<byte[]> cursor = connection.keyCommands().scan(options)) {
                while (cursor.hasNext()) {
                    cursor.next();
                    total++;
                }
            } catch (Exception e) {
                log.warn("统计在线连接数失败", e);
            }
            return total;
        });
        return count == null ? 0 : Math.max(0, count);
    }

    private void checkPendingTimeoutTasks() {
        if (pendingTaskStartMap.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        long timeoutMs = Math.max(1000L, confirmTimeoutMs);
        List<String> timeoutCorrelationIds = new ArrayList<>();
        for (Map.Entry<String, Long> entry : pendingTaskStartMap.entrySet()) {
            Long start = entry.getValue();
            if (start == null || now - start < timeoutMs) {
                continue;
            }
            String correlationId = entry.getKey();
            if (!StringUtils.hasText(correlationId)) {
                continue;
            }
            timeoutCorrelationIds.add(correlationId);
        }
        if (timeoutCorrelationIds.isEmpty()) {
            return;
        }
        // ConcurrentHashMap 的迭代器不支持 remove，这里采用二段式收集+删除，避免调度线程异常退出。
        for (String correlationId : timeoutCorrelationIds) {
            MessageDispatchTask task = pendingTaskMap.remove(correlationId);
            pendingTaskStartMap.remove(correlationId);
            if (task != null) {
                scheduleRetry(task, "broker confirm timeout");
            }
        }
    }

    private RoutingPlan resolveRoutingPlan(List<String> userIds) {
        List<String> keys = userIds.stream()
                .map(userId -> IMConstant.USER_CACHE_PREFIX + userId)
                .toList();
        List<Object> onlineRecords = redisUtil.batchGet(keys);
        Map<String, List<String>> onlineBrokerUsers = new HashMap<>();
        List<String> offlineUsers = new ArrayList<>();
        for (int i = 0; i < userIds.size(); i++) {
            String userId = userIds.get(i);
            Object record = onlineRecords != null && onlineRecords.size() > i ? onlineRecords.get(i) : null;
            IMRegisterUser registerUser = toRegisterUser(record);
            if (registerUser == null || !StringUtils.hasText(registerUser.getBrokerId())) {
                offlineUsers.add(userId);
                continue;
            }
            onlineBrokerUsers.computeIfAbsent(registerUser.getBrokerId(), key -> new ArrayList<>()).add(userId);
        }
        return new RoutingPlan(onlineBrokerUsers, offlineUsers);
    }

    private IMRegisterUser toRegisterUser(Object data) {
        if (Objects.isNull(data)) {
            return null;
        }
        if (data instanceof IMRegisterUser user) {
            return user;
        }
        return JacksonUtils.parseObject(data, IMRegisterUser.class);
    }

    private record RoutingPlan(
            Map<String, List<String>> onlineBrokerUsers,
            List<String> offlineUsers
    ) {
    }
}
