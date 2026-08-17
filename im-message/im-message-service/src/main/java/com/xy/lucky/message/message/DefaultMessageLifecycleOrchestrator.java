package com.xy.lucky.message.message;

import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMDeviceType.DeviceGroup;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.message.config.MessageSyncProperties;
import com.xy.lucky.message.message.dispatch.LightweightTimeWheel;
import com.xy.lucky.message.message.dispatch.MessageDispatchTask;
import com.xy.lucky.message.message.monitor.MessageMetricsRecorder;
import com.xy.lucky.message.message.offline.DeviceSyncStore;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.OfflineMessageService;
import com.xy.lucky.message.message.offline.PendingOfflineMessage;
import com.xy.lucky.message.message.outbox.OutboxRecordService;
import com.xy.lucky.message.mq.BrokerPublishResult;
import com.xy.lucky.message.mq.MessageBrokerPublisher;
import com.xy.lucky.message.push.OfflinePushTrigger;
import com.xy.lucky.message.routing.HrwShadowComparator;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import tools.jackson.databind.util.RawValue;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 默认消息生命周期编排器。
 * 统一承接消息实时分发、在线推送、离线存储补发、确认(ACK)与重试失败处理。
 */
@Slf4j
@Component
public class DefaultMessageLifecycleOrchestrator implements MessageLifecycleOrchestrator {

    private static final String OUTBOX_MARK_KEY_PREFIX = "im:outbox:delivered:";
    private static final int OFFLINE_REPLAY_BATCH_SIZE = 200;
    /** 单次补投最多循环几批（200×20=4000），防超大 backlog 单次调用长时间占用线程。 */
    private static final int OFFLINE_REPLAY_MAX_BATCHES = 20;
    private static final String QUEUE_FULL_REASON = "dispatch queue full";

    private final MessageBrokerPublisher messageBrokerPublisher;
    private final OfflineMessageService offlineMessageService;
    private final OutboxRecordService outboxRecordService;
    private final MessageMetricsRecorder messageMetricsRecorder;
    private final ExecutorService messagePushExecutor;
    private final ScheduledExecutorService scheduledExecutor;
    /**
     * Broker 确认回调池：{@link #send} 的确认结果在此推进 outbox 状态机，
     * 不再同步跑在 Kafka producer 网络线程 / Rabbit 确认线程上做 Dubbo RPC（见 {@code ThreadPoolConfig#outboxConfirmExecutor}）。
     */
    private final Executor outboxConfirmExecutor;
    private final OfflinePushTrigger offlinePushTrigger;
    /**
     * 下行路由读取器：进程内短 TTL 缓存收敛热路径的 {@code im:user:{uid}} Redis 读放大。
     */
    private final RouteRegistryReader routeRegistryReader;

    /**
     * per-device 同步态（P2 双写观察，默认关=零变化）。用字段注入而非构造器，避免改动既有构造器与其单测；
     * {@code syncProperties} 默认初始化为「关」，即便未注入也不 NPE（现有测试不设置它）。
     */
    @Resource
    private MessageSyncProperties syncProperties = new MessageSyncProperties();
    @Resource
    private DeviceSyncStore deviceSyncStore;

    /**
     * HRW-first 影子对账器(Phase 1，默认关=不装配)。字段注入且允许缺失:{@code shadow-enabled=false} 时
     * 该 bean 不存在,此处为 {@code null},{@link #resolveRoutingPlan} 的空判直接跳过,零开销、零行为变化。
     * 现有直接 new 编排器的单测不设置它,故不受影响。
     */
    @Autowired(required = false)
    private HrwShadowComparator hrwShadowComparator;

    private volatile List<BlockingQueue<MessageDispatchTask>> dispatchQueues = List.of();
    private final AtomicLong notificationSeq = new AtomicLong();
    private final AtomicLong correlationSeq = new AtomicLong();

    @Value("${lucky.im.message.dispatch.max-retry:3}")
    private int maxRetry;

    @Value("${lucky.im.message.dispatch.retry-delay-ms:1000}")
    private long retryDelayMs;

    @Value("${lucky.im.message.dispatch.worker-size:4}")
    private int workerSize;

    @Value("${lucky.im.message.dispatch.queue-capacity:10000}")
    private int queueCapacity;

    @Value("${lucky.im.message.dispatch.offer-timeout-ms:5}")
    private long offerTimeoutMs;

    @Value("${lucky.im.message.dispatch.retry-wheel.tick-ms:100}")
    private long retryWheelTickMs;

    @Value("${lucky.im.message.dispatch.retry-wheel.slots:512}")
    private int retryWheelSlots;

    /** 等待 Broker 确认的上限。超时即视为投递结果未知，按失败重试。 */
    @Value("${lucky.im.message.dispatch.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs;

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

    private LightweightTimeWheel retryTimeWheel;

    public DefaultMessageLifecycleOrchestrator(
            MessageBrokerPublisher messageBrokerPublisher,
            OfflineMessageService offlineMessageService,
            OutboxRecordService outboxRecordService,
            MessageMetricsRecorder messageMetricsRecorder,
            @Qualifier("messagePushExecutor") ExecutorService messagePushExecutor,
            @Qualifier("scheduledExecutor") ScheduledExecutorService scheduledExecutor,
            @Qualifier("outboxConfirmExecutor") Executor outboxConfirmExecutor,
            OfflinePushTrigger offlinePushTrigger,
            RouteRegistryReader routeRegistryReader) {
        this.messageBrokerPublisher = messageBrokerPublisher;
        this.offlineMessageService = offlineMessageService;
        this.outboxRecordService = outboxRecordService;
        this.messageMetricsRecorder = messageMetricsRecorder;
        this.messagePushExecutor = messagePushExecutor;
        this.scheduledExecutor = scheduledExecutor;
        this.outboxConfirmExecutor = outboxConfirmExecutor;
        this.offlinePushTrigger = offlinePushTrigger;
        this.routeRegistryReader = routeRegistryReader;
    }

    /**
     * 初始化分发器，构建 MQ 模板并启动任务消费循环。
     */
    @PostConstruct
    public void init() {
        int size = Math.max(1, workerSize);
        int capacity = Math.max(1000, queueCapacity);
        dispatchQueues = createDispatchQueues(size, capacity);
        messageMetricsRecorder.bindDispatchBacklogSupplier(this::dispatchBacklog);
        retryTimeWheel = new LightweightTimeWheel(retryWheelTickMs, retryWheelSlots, scheduledExecutor, messagePushExecutor);
        retryTimeWheel.start();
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
        log.info("消息生命周期编排器启动完成: event=message.dispatcher action=start status=success workerSize={} queueCapacity={} maxRetry={} retryDelayMs={} retryWheelTickMs={} retryWheelSlots={}",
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

    /** 该用户此刻在线的设备槽（在线注册表 {@code drivers} 的 key = {@code DeviceGroup} 名）。 */
    private static Set<DeviceGroup> onlineGroupsOf(IMRouteValue registerUser) {
        if (registerUser == null || registerUser.getDrivers() == null || registerUser.getDrivers().isEmpty()) {
            return Set.of();
        }
        Set<DeviceGroup> groups = java.util.EnumSet.noneOf(DeviceGroup.class);
        for (String name : registerUser.getDrivers().keySet()) {
            DeviceGroup group = IMDeviceType.parseGroupOrNull(name);
            if (group != null) {
                groups.add(group);
            }
        }
        return groups;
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
        RoutingPlan plan = resolveRoutingPlan(deduplicatedUserIds);
        // 消息体只序列化一次(RawValue 原样嵌入信封)，在线各 broker / 离线 / per-device 共用：
        // 原在线路径每 broker 各 buildPayload 一次，群消息跨 K 个 broker 会把 data 重复序列化 K 次。
        RawValue rawData = new RawValue(JacksonUtils.toJSONString(payload));
        for (Map.Entry<String, List<String>> entry : plan.onlineBrokerUsers.entrySet()) {
            enqueueOnlineDispatch(messageType, rawData, messageId, sessionId, entry.getKey(), entry.getValue());
        }
        // 离线归属：每个目标用户按 knownSlots 二选一入 per-device 或 per-user（不再双写），
        // 离线 PUSH 唤醒对「完全离线」用户照常触发。payload 原对象供离线推送(唤起 App)使用。
        routeOfflineTargets(deduplicatedUserIds, plan.offlineUsers, plan.onlineGroupsByUser(),
                messageId, messageType, rawData, payload);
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
            log.debug("实时控制消息推送跳过: event=message.realtime action=push status=skipped userId={} code={} reason=offline",
                    userId, code);
            return;
        }
        for (Map.Entry<String, List<String>> entry : plan.onlineBrokerUsers.entrySet()) {
            String payload = buildPayload(code, data, entry.getValue());
            try {
                messageBrokerPublisher.publish(messageBrokerPublisher.connectDownlinkDestination(entry.getKey()),
                        userId, payload);
            } catch (Exception e) {
                log.warn("实时控制消息推送失败: event=message.realtime action=push status=failed code={} userId={} broker={} reason={}",
                        code, userId, entry.getKey(), e.getMessage(), e);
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
                    messageBrokerPublisher.publish(messageBrokerPublisher.connectDownlinkDestination(entry.getKey()),
                            recipientId, payload);
                } catch (Exception e) {
                    log.warn("通知实时推送失败: event=notification.delivery action=push status=failed code={} userId={} broker={} reason={}",
                            code, recipientId, entry.getKey(), e.getMessage(), e);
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
     * 记录客户端 ACK：从该用户离线队列移除已确认消息，避免重连后重复补投。
     *
     * @param messageId 消息 ID
     * @param userId    用户 ID
     */
    @Override
    public void acknowledge(String messageId, String userId) {
        if (!StringUtils.hasText(messageId) || !StringUtils.hasText(userId)) {
            return;
        }
        offlineMessageService.acknowledgeDelivered(userId, messageId);
        // 送达确认(A 档)：客户端 ACK 把该 messageId 仍处 SENT 的 outbox 记录推进到 DELIVERED。
        // 1:1 精确；群聊为粗粒度——任一成员 ACK 即标记（不逐成员，逐成员需回执表）。幂等，重复 ACK 空操作。
        // 推进失败不能影响离线清理主链路，故吞异常。
        try {
            if (outboxRecordService.markDeliveredByMessageId(messageId)) {
                messageMetricsRecorder.onDelivered();
            }
        } catch (Exception e) {
            log.warn("标记送达失败: event=message.ack action=mark-delivered status=failed messageId={} userId={} reason={}",
                    messageId, userId, e.getMessage(), e);
        }
    }

    /**
     * 离线归属：把每个目标用户<b>二选一</b>放进 per-device 或 per-user，去掉此前「per-user + per-device 双写」
     * 与「knownSlots 为空回退全 {@link DeviceGroup#values()}」的孤儿队列。
     * <ul>
     *   <li><b>有已知设备槽</b>（{@link DeviceSyncStore#knownSlots}，登录时写入）→ 只按「已知槽 − 在线槽」入
     *       per-device 队列，<b>不写</b> per-user。离线槽由该端重连触发 {@link #replayForDevice}「按槽推」补齐；
     *       在线槽已由 {@code onlineBrokerUsers} 实时推达，不重复入队。</li>
     *   <li><b>无已知槽</b>（从未登录/槽过期/清过 Redis）<b>且完全离线</b> → 只写 per-user 单队列，首登任意端由
     *       {@link #replayOfflineMessages} 回放。无已知槽但部分在线者，在线端已实时收，离线端未知不投（best-effort，
     *       下次登录记录槽后自愈）。</li>
     * </ul>
     * 同一用户 XOR 归属 → 控制器两条 replay 都跑时其一必空，天然不双投。
     * <p>离线 PUSH 唤醒对<b>完全离线</b>用户照常触发（被杀/后台时的唯一触达），与走哪条队列无关；每消息一次、语义不变。
     * <p>data 只序列化一次（{@code rawData} 原样嵌入信封），{@code numericMessageId} 只解析一次。
     * per-device 关（{@code enabled=false}）时 {@code known} 恒为空 → 退化为纯 per-user，行为零变化。
     */
    private void routeOfflineTargets(List<String> targetUsers, List<String> offlineUsers,
                                     Map<String, Set<DeviceGroup>> onlineGroupsByUser,
                                     String messageId, Integer messageType, RawValue rawData, Object payload) {
        if (CollectionUtils.isEmpty(targetUsers)) {
            return;
        }
        Long numericMessageId = messageId != null ? Long.valueOf(messageId) : null;
        boolean perDeviceOn = syncProperties.getPerDevice().isEnabled() && deviceSyncStore != null;
        Set<String> fullyOffline = CollectionUtils.isEmpty(offlineUsers) ? Set.of() : new HashSet<>(offlineUsers);

        List<PendingOfflineMessage> perUserItems = new ArrayList<>();
        List<DeviceSyncStore.DeviceSyncItem> deviceItems = new ArrayList<>();
        for (String userId : targetUsers) {
            Set<DeviceGroup> known = perDeviceOn ? deviceSyncStore.knownSlots(userId) : null;
            if (known != null && !known.isEmpty()) {
                // 归 per-device：只扣「已知槽 − 在线槽」，绝不写 per-user
                Set<DeviceGroup> offlineSlots = EnumSet.copyOf(known);
                offlineSlots.removeAll(onlineGroupsByUser.getOrDefault(userId, Set.of()));
                for (DeviceGroup group : offlineSlots) {
                    deviceItems.add(new DeviceSyncStore.DeviceSyncItem(userId, group, OfflineMessageRecord.builder()
                            .messageId(numericMessageId)
                            .messageType(messageType)
                            .payload(buildPayload(messageType, rawData, List.of(userId), group.name()))
                            .build()));
                }
            } else if (fullyOffline.contains(userId)) {
                // 归 per-user：仅「完全离线 且 无已知槽（或 per-device 关）」，首登任意端由 replayOfflineMessages 回放
                perUserItems.add(new PendingOfflineMessage(userId, OfflineMessageRecord.builder()
                        .messageId(numericMessageId)
                        .messageType(messageType)
                        .payload(buildPayload(messageType, rawData, List.of(userId)))
                        .build()));
            }
            // else：无已知槽且部分在线 → 在线槽已实时推达，离线槽未知不投（best-effort）
        }

        if (!perUserItems.isEmpty()) {
            offlineMessageService.storeBatch(perUserItems);
        }
        if (perDeviceOn && !deviceItems.isEmpty()) {
            deviceSyncStore.storeBatch(deviceItems);
        }
        // 离线 PUSH 唤醒：对「完全离线」用户照常触发（覆盖走 per-device 的 known-slot 与走 per-user 的 unknown-slot 两类）。
        // 异步 + 不抛异常，绝不影响上面的离线补投主链路。
        if (!fullyOffline.isEmpty()) {
            offlinePushTrigger.onOffline(offlineUsers, messageType, payload, messageId);
        }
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
        IMRouteValue onlineUser = getOnlineUser(userId);
        Set<String> brokers = onlineUser == null ? Set.of() : onlineUser.allBrokerIds();
        if (brokers.isEmpty()) {
            return;
        }
        // 分页补投：循环拉取直到拉空，避免大 backlog(>单批)被静默漏补；硬上限防单次调用长时间占用线程。
        for (int batch = 0; batch < OFFLINE_REPLAY_MAX_BATCHES; batch++) {
            List<OfflineMessageRecord> records = offlineMessageService.pull(userId, OFFLINE_REPLAY_BATCH_SIZE);
            if (CollectionUtils.isEmpty(records)) {
                break;
            }
            for (OfflineMessageRecord record : records) {
                // 补投同样要覆盖该用户的全部在线端所在节点，否则只有一个端能收到补发
                for (String broker : brokers) {
                    // 离线记录不带 sessionId → 传 null，outbox 层按 messageId 兜底分片
                    enqueueDispatch(String.valueOf(record.messageId()), null, broker, List.of(userId),
                            record.payload(), 0, System.currentTimeMillis());
                }
            }
            // 已持久化入 outbox（createPending 阻塞到落库）→ 释放 DB claim，消除 5min claim 过期后的重复下发。
            // Redis 兜底记录无 offlineId/lockToken，ack 天然过滤；它保留到客户端业务 ACK 再删除，
            // 从而覆盖“pull 后、写 Outbox 前”进程崩溃窗口。
            offlineMessageService.ack(userId, records);
            boolean containsRedisFallback = records.stream()
                    .anyMatch(record -> record.offlineId() == null || !StringUtils.hasText(record.lockToken()));
            if (containsRedisFallback) {
                // Redis pull 非破坏：客户端 ACK 前再次 pull 会返回同一批。当前 replay 调用必须停止翻页，
                // 否则满批(200)时会在 20 轮内把同一批重复写入 4000 个 outbox。
                break;
            }
            if (records.size() < OFFLINE_REPLAY_BATCH_SIZE) {
                break;
            }
        }
        // 安全网:去双写后 known-slot 用户的离线消息只在 per-device 队列,唯一排空口是「按槽推」。
        // 即便客户端 /offline/replay 漏传 deviceType,也按「此刻在线端的设备组」补排本端 per-device 槽,
        // 避免消息滞留到 TTL(archive 关时无历史拉取兜底)。与控制器显式 replayForDevice 同槽叠加时,
        // 重复拉取由客户端 messageId 去重吸收(与既有 per-user/per-device 双回放同源,codebase 已容忍)。
        if (syncProperties.getPerDevice().isEnabled() && deviceSyncStore != null) {
            for (DeviceGroup group : onlineGroupsOf(onlineUser)) {
                replayDeviceGroup(userId, group, brokers);
            }
        }
    }

    /**
     * per-device 补投（P2，为后续 im-connect 按设备槽触发预留；<b>当前不在默认补投链路上</b>）。
     * 从该设备槽同步队列非破坏性拉取一批并投递；ACK 前重复拉返回同批，故单批后即停，靠
     * {@link #acknowledgeForDevice} 删除后由客户端再次触发翻页。
     */
    @Override
    public void replayForDevice(String userId, String deviceType) {
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(deviceType) || deviceSyncStore == null) {
            return;
        }
        IMRouteValue onlineUser = getOnlineUser(userId);
        Set<String> brokers = onlineUser == null ? Set.of() : onlineUser.allBrokerIds();
        if (brokers.isEmpty()) {
            return;
        }
        replayDeviceGroup(userId, IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB).getGroup(), brokers);
    }

    /** per-device ACK：客户端确认后从对应设备槽删除该 messageId（P2），让 per-device 队列自清。 */
    @Override
    public void acknowledgeForDevice(String messageId, String userId, String deviceType) {
        if (!StringUtils.hasText(messageId) || !StringUtils.hasText(userId) || !StringUtils.hasText(deviceType)
                || deviceSyncStore == null) {
            return;
        }
        DeviceGroup group = IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB).getGroup();
        deviceSyncStore.acknowledgeDelivered(userId, group, messageId);
        // 推进该设备槽同步水位到已 ACK 的 messageId（雪花全局单调，用于观测该端同步进度）；非数字则跳过，不影响 ACK 主链路
        try {
            deviceSyncStore.advanceCursor(userId, group, Long.parseLong(messageId));
        } catch (NumberFormatException ignore) {
            // messageId 理论上是数字雪花，异常仅跳过水位推进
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
                log.error("消息分发循环异常: event=message.dispatch action=loop status=failed workerIndex={}",
                        workerIndex, e);
            }
        }
    }

    /**
     * 投递一条任务并按其<b>自身</b>的确认结果推进 outbox 状态机。
     *
     * <p>发布门面把 Rabbit publisher confirm / return 与 Kafka send future 收敛为统一结果：
     * 成功推进 outbox，不可路由转离线，其它失败进入有界重试。</p>
     *
     * <p>确认回调必须 <b>Async</b> 切到 {@link #outboxConfirmExecutor}：future 由 Kafka producer 网络线程 /
     * Rabbit 确认线程完成，若在其上同步做 markSent 等 Dubbo RPC 与离线落库，一次慢 RPC 就会卡住整个
     * producer 的收发与后续所有确认。回调内异常在此兜底记录，否则会被 CompletableFuture 静默吞掉。</p>
     */
    private void send(MessageDispatchTask task) {
        String destination = messageBrokerPublisher.connectDownlinkDestination(task.brokerId());
        messageBrokerPublisher.publishConfirmed(destination, task.messageId(), task.payload(), task.correlationId())
                .orTimeout(Math.max(1000L, confirmTimeoutMs), TimeUnit.MILLISECONDS)
                .whenCompleteAsync((result, ex) -> {
                    try {
                        onConfirm(task, result, ex);
                    } catch (Exception e) {
                        log.error("发布确认处理异常: event=message.dispatch action=confirm status=failed messageId={} outboxId={}",
                                task.messageId(), task.outboxId(), e);
                    }
                }, outboxConfirmExecutor);
    }

    /** 确认结果驱动 outbox 状态机；仅 ack 且未被 return 才算投递成功。 */
    void onConfirm(MessageDispatchTask task, BrokerPublishResult result, Throwable ex) {
        if (ex != null) {
            scheduleRetry(task, "broker confirm timeout: " + ex);
            return;
        }
        if (result != null && result.unroutable()) {
            // NO_ROUTE = 接收方当前无可路由队列(离线/未连某节点)。直接转离线，不走 broker 重试：
            // 对离线用户反复重投同一路由键是徒劳的「重复投递」，且把老消息推后重发会打乱时序；
            // 离线消息由接收方重连时按 sequence 有序拉取，既不丢也不乱序。
            handleUnroutable(task, result.reason());
            return;
        }
        if (result != null && result.success()) {
            outboxRecordService.markSent(task.outboxId(), shardKeyOf(task), task.attempt() + 1);
            messageMetricsRecorder.onDispatchSuccess(java.time.Duration.ofMillis(System.currentTimeMillis() - task.firstEnqueueAt()));
            return;
        }
        scheduleRetry(task, result == null ? "no confirm" : result.reason());
    }

    /**
     * 从指定设备槽同步队列非破坏性拉取一批并投递到该用户当前全部在线端。
     * ACK 前重复拉返回同批（幂等靠客户端 {@code messageId} 去重 + {@link #acknowledgeForDevice} 删除后翻页）。
     * 存量 payload 已烘入 {@code targetDeviceGroup}（见 {@link #routeOfflineTargets}），下行天然「按槽推」。
     */
    private void replayDeviceGroup(String userId, DeviceGroup group, Set<String> brokers) {
        if (deviceSyncStore == null || group == null || brokers.isEmpty()) {
            return;
        }
        List<OfflineMessageRecord> records = deviceSyncStore.pull(userId, group, OFFLINE_REPLAY_BATCH_SIZE);
        for (OfflineMessageRecord record : records) {
            for (String broker : brokers) {
                enqueueDispatch(String.valueOf(record.messageId()), null, broker, List.of(userId),
                        record.payload(), 0, System.currentTimeMillis());
            }
        }
    }

    /**
     * 处理无法路由(NO_ROUTE)：接收方当前无可路由队列(离线/未连)。
     * 置 DLX 终态并转离线存储——不再 broker 重试，从根上消除对离线用户的重复投递与时序错乱。
     */
    private void handleUnroutable(MessageDispatchTask task, String reason) {
        // NO_ROUTE = 缓存的路由指向已失效/换节点的 broker（或该端刚下线）。失效这些用户的进程内路由缓存，
        // 下一条即回 Redis 取新路由，避免在 TTL 窗口内持续误投旧节点；本条已由下面转离线兜底接住（不丢）。
        invalidateCachedRoutes(task.userIds());
        failOverToOffline(task, reason);
    }

    private void scheduleRetry(MessageDispatchTask task, String reason) {
        if (task.attempt() + 1 > maxRetry) {
            log.warn("消息投递重试耗尽: event=message.dispatch action=retry status=exhausted messageId={} userCount={} reason={}",
                    task.messageId(), task.userIds() == null ? 0 : task.userIds().size(), reason);
            messageMetricsRecorder.onDispatchFailed(java.time.Duration.ofMillis(System.currentTimeMillis() - task.firstEnqueueAt()));
            failOverToOffline(task, reason);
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
            log.warn("时间轮调度失败: event=message.dispatch action=schedule-retry status=degraded messageId={} delayMs={} reason={}",
                    task.messageId(), delay, e.getMessage(), e);
            scheduledExecutor.schedule(() -> offerDispatch(task), delay, TimeUnit.MILLISECONDS);
        }
    }

    private void offerDispatch(MessageDispatchTask task) {
        BlockingQueue<MessageDispatchTask> queue = queueForTask(task);
        boolean offered;
        try {
            long timeout = Math.max(0L, offerTimeoutMs);
            offered = timeout == 0L ? queue.offer(task) : queue.offer(task, timeout, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            offered = false;
        }
        if (!offered) {
            scheduleRetry(task, QUEUE_FULL_REASON);
        }
    }

    /**
     * 归一化目标用户集合：过滤空值并去重，保证后续路由与状态更新输入稳定。
     */
    private List<String> normalizeTargetUsers(Collection<String> targetUserIds) {
        if (targetUserIds.size() == 1) {
            String only = targetUserIds.iterator().next();
            return StringUtils.hasText(only) ? List.of(only) : List.of();
        }
        Map<String, Boolean> seen = new java.util.LinkedHashMap<>(Math.max(16, targetUserIds.size() * 2));
        for (String userId : targetUserIds) {
            if (StringUtils.hasText(userId)) {
                seen.putIfAbsent(userId, Boolean.TRUE);
            }
        }
        return seen.isEmpty() ? List.of() : new ArrayList<>(seen.keySet());
    }

    /**
     * 构建发送给 connect 节点的标准消息载荷。
     */
    private String buildPayload(Integer messageType, Object payload, List<String> userIds) {
        return buildPayload(messageType, payload, userIds, null);
    }

    /**
     * @param targetDeviceGroup 非空时把「按槽推」定向烘进信封（per-device 同步批），下行只投该设备槽；
     *                          为空=现状全通道投递（{@code IMessageWrap} 的 {@code @JsonInclude(NON_NULL)} 保证不出现在报文里）。
     */
    private String buildPayload(Integer messageType, Object payload, List<String> userIds, String targetDeviceGroup) {
        IMessageWrap<Object> wrapper = new IMessageWrap<>()
                .setCode(messageType)
                .setData(payload)
                .setIds(userIds)
                .setTargetDeviceGroup(targetDeviceGroup);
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
        String destination = messageBrokerPublisher.connectDownlinkDestination(brokerId);
        Long outboxId = outboxRecordService.createPending(
                messageId,
                sessionId,
                payload,
                messageBrokerPublisher.transport(),
                destination
        );
        MessageDispatchTask task = new MessageDispatchTask(
                buildCorrelationId(messageId, brokerId),
                messageId,
                sessionId,
                outboxId,
                brokerId,
                userIds,
                payload,
                attempt,
                firstEnqueueAt
        );
        offerDispatch(task);
        messageMetricsRecorder.onDispatchCreated();
    }

    private List<BlockingQueue<MessageDispatchTask>> createDispatchQueues(int workers, int totalCapacity) {
        int queueCount = Math.max(1, workers);
        int perQueueCapacity = Math.max(1, (int) Math.ceil((double) totalCapacity / queueCount));
        List<BlockingQueue<MessageDispatchTask>> queues = new ArrayList<>(queueCount);
        for (int i = 0; i < queueCount; i++) {
            queues.add(new ArrayBlockingQueue<>(perQueueCapacity));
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
            // correlationId 每次发送都带本地单调序列（唯一），无法据此判在途，故以 nextTryTime 时效为准。
            // 过滤/排序下沉到 DB（命中 (status, next_try_time) 复合索引），大表下高效且公平（老记录先补）。
            long now = System.currentTimeMillis();
            long dueBefore = now - Math.max(1000L, outboxRecoveryStaleMs);
            List<ImOutboxPo> records = outboxRecordService.recoverPending(dueBefore, outboxRecoveryLimit);
            if (CollectionUtils.isEmpty(records)) {
                return;
            }
            // 领取即续租：把本批记录的 next_try_time 推进一个陈旧窗口，使其在重投落定前对下一轮扫描不可见，
            // 消除「同一条记录被连续多轮扫描重复领取 → 重复发布」的放大（重复投递根因）。
            long leaseUntil = now + Math.max(1000L, outboxRecoveryStaleMs);
            int recovered = 0;
            for (ImOutboxPo record : records) {
                if (record == null || record.getId() == null || record.getMessageId() == null
                        || !StringUtils.hasText(record.getRoutingKey()) || record.getPayload() == null) {
                    continue;
                }
                // 原子领取：DB 条件更新，仅 PENDING 且 next_try_time 仍陈旧才领到并续租。
                // 并发多实例只有一个能领到该记录，未领到(已被他人领/状态已变)则跳过 → 跨实例杜绝重复投递。
                if (!outboxRecordService.claimForRecovery(record.getId(), record.getShardKey(), dueBefore, leaseUntil)) {
                    continue;
                }
                String payload = payloadToString(record.getPayload());
                List<String> userIds = extractUserIds(payload);
                String messageId = String.valueOf(record.getMessageId());
                MessageDispatchTask task = new MessageDispatchTask(
                        buildCorrelationId(messageId, record.getRoutingKey()),
                        messageId,
                        record.getShardKey() == null ? null : String.valueOf(record.getShardKey()),
                        record.getId(),
                        record.getRoutingKey(),
                        userIds,
                        payload,
                        Math.max(0, Optional.ofNullable(record.getAttempts()).orElse(0)),
                        now
                );
                offerDispatch(task);
                recovered++;
            }
            log.info("恢复待投递 outbox 完成: event=message.outbox action=recover status=success scanned={} recovered={}",
                    records.size(), recovered);
        } catch (Exception e) {
            log.error("恢复待投递 outbox 失败: event=message.outbox action=recover status=failed", e);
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
            log.warn("恢复 outbox 目标解析失败: event=message.outbox action=parse-target status=failed payloadSize={} reason={}",
                    payload == null ? 0 : payload.length(), e.getMessage(), e);
            return List.of();
        }
    }

    /**
     * 将离线用户消息落库到 Redis，供后续上线补发。
     */
    private void storeOfflineMessage(String userId, String messageId, Integer messageType, String payload) {
        // 防御性解析：messageId 异常(非雪花)不应让 confirm 回调抛 NFE 中断投递
        offlineMessageService.store(userId, OfflineMessageRecord.builder()
                .messageId(parseLongOrNull(messageId))
                .messageType(messageType)
                .payload(payload)
                .build());
    }

    /**
     * NO_ROUTE / 重试耗尽的兜底：<b>先离线落库成功，再置 outbox DLX 终态</b>。
     * 顺序不能反：若先 markDlx 再落离线且落库抛异常，消息既不在 outbox 可恢复集合里也不在离线队列 → 真丢；
     * 现在落库失败即不置终态，outbox 记录仍 PENDING，由 {@link #recoverPendingOutbox} 补投兜底（at-least-once）。
     */
    private void failOverToOffline(MessageDispatchTask task, String reason) {
        try {
            storeOfflinePayloadForUsers(task.userIds(), task.messageId(), task.payload());
        } catch (RuntimeException e) {
            log.warn("离线兜底落库失败，保留 outbox 待恢复: event=message.dispatch action=fail-over-offline status=failed messageId={} outboxId={} userCount={} reason={}",
                    task.messageId(), task.outboxId(), task.userIds() == null ? 0 : task.userIds().size(), e.getMessage());
            return;
        }
        outboxRecordService.markDlx(task.outboxId(), shardKeyOf(task), task.attempt() + 1, reason);
    }

    /**
     * 在重试耗尽后，按用户维度降级为离线消息存储（批量入库）。
     * <p>群消息一个 broker 任务的 payload 是 {@code ids=[u1..uN]} 的信封；此处<b>逐用户重建 {@code ids=[userId]}</b>
     * 的载荷再入各自离线队列——否则 N 个用户各自回放时都会拿到全量 ids 的信封，投递侧再按 ids 扇出即 N² 回放。
     */
    private void storeOfflinePayloadForUsers(List<String> userIds, String messageId, String payload) {
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }
        Long numericMessageId = parseLongOrNull(messageId);
        List<PendingOfflineMessage> items = new ArrayList<>(userIds.size());
        for (Map.Entry<String, String> entry : perUserPayloads(userIds, payload).entrySet()) {
            items.add(new PendingOfflineMessage(entry.getKey(), OfflineMessageRecord.builder()
                    .messageId(numericMessageId)
                    .payload(entry.getValue())
                    .build()));
        }
        offlineMessageService.storeBatch(items);
        // 曾在线但投递重试耗尽，等价于离线：同样触发系统推送。dispatch 阶段该用户在线故未推过，
        // 此处是唯一推送点；幂等键 messageId+userId 保证不与其它路径重复。
        offlinePushTrigger.onOffline(userIds, null, payload, messageId);
    }

    /**
     * 把多用户信封拆成「用户 → 只含该用户 ids 的信封」。单用户任务直接复用原载荷；
     * 解析失败（非标准信封）时退化为各用户共用原载荷，只降级不阻断兜底。data 只重序列化一次（RawValue 嵌入）。
     */
    private Map<String, String> perUserPayloads(List<String> userIds, String payload) {
        Map<String, String> result = new LinkedHashMap<>(Math.max(16, userIds.size() * 2));
        if (userIds.size() == 1) {
            result.put(userIds.getFirst(), payload);
            return result;
        }
        @SuppressWarnings("unchecked")
        IMessageWrap<Object> wrapper = JacksonUtils.parseObject(payload, IMessageWrap.class);
        if (wrapper == null) {
            log.warn("离线兜底信封解析失败，按原载荷落库: event=message.dispatch action=split-payload status=degraded payloadSize={}",
                    payload == null ? 0 : payload.length());
            for (String userId : userIds) {
                result.put(userId, payload);
            }
            return result;
        }
        wrapper.setData(wrapper.getData() == null ? null : new RawValue(JacksonUtils.toJSONString(wrapper.getData())));
        for (String userId : userIds) {
            result.put(userId, JacksonUtils.toJSONString(wrapper.setIds(List.of(userId))));
        }
        return result;
    }

    /**
     * 失效一批用户的进程内路由缓存（NO_ROUTE 反馈路由已陈旧时调用）；缓存关闭时为空操作。
     */
    private void invalidateCachedRoutes(List<String> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }
        for (String userId : userIds) {
            routeRegistryReader.invalidate(userId);
        }
    }

    /** 注册表里的 loginTime 是字符串；转 Long 供展示与排序，非法/缺失一律 null（当作未知，不抛）。 */
    private Long parseLoginTime(String loginTime) {
        return parseLongOrNull(loginTime);
    }

    /**
     * 「已登录设备」列表：直接读在线注册表，不落库——它表达的是<b>此刻还连着的端</b>，
     * 不是历史登录记录（用户杀进程/断网后该端即从列表消失）。
     *
     * <p>每组至多一台是注册表的键结构决定的（按 DeviceGroup 存），不是这里筛出来的。
     */
    @Override
    public List<IMOnlineDevice> queryOnlineDevices(String userId, String currentDevice) {
        if (!StringUtils.hasText(userId)) {
            return List.of();
        }
        IMRouteValue registerUser = getOnlineUser(userId);
        if (registerUser == null || registerUser.getDrivers() == null) {
            return List.of();
        }
        List<IMOnlineDevice> devices = new ArrayList<>(registerUser.getDrivers().size());
        for (Map.Entry<String, IMRouteValue.Driver> entry : registerUser.getDrivers().entrySet()) {
            IMRouteValue.Driver driver = entry.getValue();
            if (driver == null) {
                continue;
            }
            // 「本机」按 deviceType 判定：同组只可能有一台，故 type 相同即同一端
            boolean current = StringUtils.hasText(currentDevice)
                    && currentDevice.equalsIgnoreCase(driver.deviceType());
            // loginTime 在注册表里以 String 承载（Redis 双读兼容，见 IMRouteValue.Driver），
            // 出口转回 Long，让 API 给客户端的是数字；脏值/缺失一律当未知（null）
            devices.add(new IMOnlineDevice(entry.getKey(), driver.deviceType(),
                    parseLoginTime(driver.loginTime()), current));
        }
        // 登录时间倒序（新登录在前）；灰度期老记录无 loginTime，排最后而不是被丢掉
        devices.sort(Comparator.comparing(IMOnlineDevice::loginTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return devices;
    }

    @Override
    public void forceLogoutDevice(String userId, String deviceType) {
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(deviceType)) {
            return;
        }
        IMRouteValue registerUser = getOnlineUser(userId);
        Set<String> brokers = registerUser == null ? Set.of() : registerUser.allBrokerIds();
        if (brokers.isEmpty()) {
            log.debug("踢出指令跳过: event=user.session action=force-logout status=skipped userId={} deviceType={} reason=offline",
                    userId, deviceType);
            return;
        }
        // 广播到该用户所有 broker：目标 channel 只在其中一个节点上，其余节点 removeChannel 找不到即空操作。
        // 这样无需先定位节点，也不会因注册表与真实连接短暂不一致而踢空。
        IMessageWrap<Object> wrap = new IMessageWrap<>()
                .setCode(IMessageType.FORCE_LOGOUT.getCode())
                .setIds(List.of(userId))
                .setDeviceType(deviceType)
                .setMessage("您的账号已在该设备退出登录");
        String payload = JacksonUtils.toJSONString(wrap);
        for (String broker : brokers) {
            try {
                messageBrokerPublisher.publish(messageBrokerPublisher.connectDownlinkDestination(broker),
                        userId, payload);
            } catch (Exception e) {
                log.warn("踢出指令投递失败: event=user.session action=force-logout status=failed userId={} deviceType={} broker={} reason={}",
                        userId, deviceType, broker, e.getMessage(), e);
            }
        }
        log.info("踢出指令已投递: event=user.session action=force-logout status=sent userId={} deviceType={} brokerCount={}",
                userId, deviceType, brokers.size());
    }

    private IMRouteValue getOnlineUser(String userId) {
        return routeRegistryReader.read(userId);
    }

    private String buildCorrelationId(String messageId, String brokerId) {
        return messageId + ":" + brokerId + ":" + correlationSeq.incrementAndGet();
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

    /**
     * HRW-first 影子对账(Phase 1):把本次权威路由结果与 HRW 预测并行比对打点，<b>不改变投递</b>。
     * 默认关(bean 不装配)时此调用为纯空判、零开销。比对器内部已吞异常，绝不影响投递。
     */
    private void shadowCompare(String userId, Set<String> authoritativeBrokers) {
        HrwShadowComparator comparator = hrwShadowComparator;
        if (comparator != null) {
            comparator.record(userId, authoritativeBrokers);
        }
    }

    /**
     * 解析路由计划：把目标用户按其**全部在线端所在的 broker** 分组。
     * <p>
     * 多端可能分别连在不同 connect 节点，故一个用户可同时出现在多个 broker 分组下——每个节点只向
     * 本地 channel 投递，不会重复。仅当用户所有端都不在线（无任何 broker）时才计入 offlineUsers。
     */
    private RoutingPlan resolveRoutingPlan(List<String> userIds) {
        if (userIds.size() == 1) {
            String userId = userIds.getFirst();
            IMRouteValue registerUser = getOnlineUser(userId);
            Set<String> brokers = registerUser == null ? Set.of() : registerUser.allBrokerIds();
            shadowCompare(userId, brokers);
            Map<String, Set<DeviceGroup>> onlineGroups = Map.of(userId, onlineGroupsOf(registerUser));
            if (brokers.isEmpty()) {
                return new RoutingPlan(Map.of(), List.of(userId), onlineGroups);
            }
            Map<String, List<String>> plan = new HashMap<>(brokers.size());
            for (String broker : brokers) {
                plan.put(broker, List.of(userId));
            }
            return new RoutingPlan(plan, List.of(), onlineGroups);
        }
        // 未命中缓存的用户合并成一次 MGET；命中的直接复用（离线用户不在返回 Map 中 → get 得 null）
        Map<String, IMRouteValue> registry = routeRegistryReader.readAll(userIds);
        Map<String, List<String>> onlineBrokerUsers = new HashMap<>();
        Map<String, Set<DeviceGroup>> onlineGroups = new HashMap<>(userIds.size());
        List<String> offlineUsers = new ArrayList<>();
        for (String userId : userIds) {
            IMRouteValue registerUser = registry.get(userId);
            onlineGroups.put(userId, onlineGroupsOf(registerUser));
            Set<String> brokers = registerUser == null ? Set.of() : registerUser.allBrokerIds();
            shadowCompare(userId, brokers);
            if (brokers.isEmpty()) {
                offlineUsers.add(userId);
                continue;
            }
            for (String broker : brokers) {
                onlineBrokerUsers.computeIfAbsent(broker, key -> new ArrayList<>()).add(userId);
            }
        }
        return new RoutingPlan(onlineBrokerUsers, offlineUsers, onlineGroups);
    }

    private record RoutingPlan(
            Map<String, List<String>> onlineBrokerUsers,
            List<String> offlineUsers,
            /** 每个目标用户此刻在线的设备槽（用于 per-device：只给「离线设备槽」入队，在线槽已实时推达）。 */
            Map<String, Set<DeviceGroup>> onlineGroupsByUser
    ) {
    }
}
