package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.redis.RouteValueCodec;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Channel 清理工具
 * 统一处理连接断开时的内存映射与 Redis 状态清理
 */
@Slf4j(topic = LogConstant.Channel)
@Component
public class ChannelCleanupHelper {

    private static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_TYPE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);
    private static final AttributeKey<Boolean> CLEANUP_STARTED_ATTR =
            AttributeKey.valueOf("im_channel_cleanup_started");
    private static final AtomicLong REJECTED_ROUTE_CLEANUPS = new AtomicLong();
    private static final AtomicLong CAS_CONFLICT_GIVEUPS = new AtomicLong();
    private static final AtomicLong COALESCED_ROUTE_CLEANUPS = new AtomicLong();

    /**
     * 在途/待处理的清理键（值为脏标记）。存在即表示已有任务在跑，重复提交只置脏不再排队，
     * 使队列深度由「不同用户+设备分组数」而非「断连事件数」决定——重连风暴下这是数量级的差别。
     */
    private final ConcurrentHashMap<String, Boolean> pendingCleanups = new ConcurrentHashMap<>();

    /**
     * CAS 冲突重试上限。冲突意味着期间有并发写入（几乎总是同端顶替登录），此时新写入的 driver
     * 才是最新意图；重试两三次仍冲突说明该用户正被高频改写，继续重试只是徒增 Redis 压力。
     */
    private static final int MAX_CAS_ATTEMPTS = 3;

    @Autowired
    private DeviceChangeNotifier deviceChangeNotifier;

    @Value("${brokerId}")
    private String brokerId;

    @Resource
    private UserChannelMap userChannelMap;

    @Resource
    private NettyProperties nettyProperties;

    @Autowired
    private UserRouteStore userRouteStore;

    /** 测试默认同步执行；Spring 运行时注入有界线程池。 */
    @Resource(name = "routeCleanupExecutor")
    private Executor routeCleanupExecutor = Runnable::run;

    /**
     * 完整清理连接关联的所有资源
     *
     * @param ctx          ChannelHandlerContext
     * @param reason       清理原因 (用于日志)
     * @param closeChannel 是否关闭 Channel
     */
    public void cleanup(ChannelHandlerContext ctx, String reason, boolean closeChannel) {
        if (ctx == null) return;
        cleanup(ctx.channel(), reason, closeChannel);
    }

    /**
     * 完整清理连接关联的所有资源
     *
     * @param channel      Channel
     * @param reason       清理原因 (用于日志)
     * @param closeChannel 是否关闭 Channel
     */
    public void cleanup(Channel channel, String reason, boolean closeChannel) {
        if (channel == null) return;

        // timeout、exceptionCaught、handlerRemoved、closeFuture 可能同时到达；Redis 清理只允许触发一次。
        if (!channel.attr(CLEANUP_STARTED_ATTR).compareAndSet(null, Boolean.TRUE)) {
            if (closeChannel && channel.isActive()) {
                channel.close();
            }
            return;
        }

        String userId = channel.attr(USER_ID_ATTR).get();
        String deviceType = channel.attr(DEVICE_TYPE_ATTR).get();

        // 1. 清理本地内存映射
        userChannelMap.removeByChannel(channel);

        // 2. I/O 路径不等待 Redis；先关闭连接。
        if (closeChannel && channel.isActive()) {
            channel.close();
        }

        // 3. Redis 清理下放到有界执行器。队列过载时由登录路由的短 TTL 最终兜底。
        if (StringUtils.hasText(userId)) {
            cleanupRouteAsync(userId, deviceType);
        }

        if (log.isDebugEnabled()) {
            log.debug("连接资源清理完成: event=connect.channel action=cleanup status=success userId={} device={} channelId={} reason={}",
                    userId, deviceType, channel.id().asShortText(), reason);
        }
    }

    /**
     * 提交一次按当前本地连接状态判定的路由清理。登录与断连交叉时，登录完成后的补偿也调用此入口，
     * 保证“清理先读到空键、登录随后写入”的竞态最终仍会被第二次清理收敛。
     */
    public void cleanupRouteAsync(String userId, String deviceType) {
        if (!StringUtils.hasText(userId)) {
            return;
        }
        String key = coalesceKey(userId, deviceType);

        // 同键清理是「读当前状态再收敛」的幂等操作，重复排队只是浪费。但**不能**简单丢弃后来者：
        // 在途任务可能已经读过状态，晚到的断连意图会被它漏掉。这里用脏标记——有在途任务时只置脏，
        // 由它收尾时再跑一轮，既合并了排队又不丢意图。
        boolean[] startWorker = {false};
        pendingCleanups.compute(key, (k, dirty) -> {
            if (dirty == null) {
                startWorker[0] = true;
                return Boolean.FALSE;
            }
            return Boolean.TRUE;
        });
        if (!startWorker[0]) {
            COALESCED_ROUTE_CLEANUPS.incrementAndGet();
            return;
        }

        try {
            routeCleanupExecutor.execute(() -> runCoalescedCleanup(key, userId, deviceType));
        } catch (RejectedExecutionException rejected) {
            // 必须回滚占位，否则该键会永久卡住，后续断连再也进不了队列
            pendingCleanups.remove(key);
            long total = REJECTED_ROUTE_CLEANUPS.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("Redis 路由清理队列已满，交由 TTL 兜底: event=connect.route action=cleanup-submit status=degraded rejected={} userId={}",
                        total, userId);
            }
        }
    }

    /**
     * 执行清理，并在收尾时检查期间是否又有新的清理意图（脏标记）；有则再跑一轮。
     *
     * <p>{@code remove(key, FALSE)} 是原子的：值仍为 FALSE 才移除。若此刻并发 submit 把值置成了 TRUE，
     * 移除失败，本任务继续循环处理那次意图——submit 侧因此不会误判「无人在途」而重复投递。</p>
     */
    private void runCoalescedCleanup(String key, String userId, String deviceType) {
        try {
            while (true) {
                cleanupRedisRouteSafely(userId, deviceType);
                if (pendingCleanups.remove(key, Boolean.FALSE)) {
                    return;
                }
                pendingCleanups.put(key, Boolean.FALSE);
            }
        } catch (RuntimeException unexpected) {
            // 兜底：异常也必须让出占位，否则该键永久卡死
            pendingCleanups.remove(key);
            throw unexpected;
        }
    }

    /** 合并粒度取到设备分组：不同端的断连是互不相干的清理意图，不能相互吞掉。 */
    private static String coalesceKey(String userId, String deviceType) {
        IMDeviceType.DeviceGroup group = IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB).getGroup();
        return userId + ' ' + group.name();
    }

    private void cleanupRedisRouteSafely(String userId, String deviceType) {
        try {
            cleanupRedisRoute(userId, deviceType);
        } catch (RuntimeException e) {
            log.warn("异步清理 Redis 路由失败，交由 TTL 兜底: event=connect.route action=cleanup status=degraded userId={} device={} reason={}",
                    userId, deviceType, e.getMessage(), e);
        }
    }

    /**
     * 清理 Redis 全局路由（按分组精细化）。
     *
     * <p>同账号多端在线场景下，某一端断开必须只剔除<b>该端自己</b>的 driver，否则下游据残留 driver
     * 误判该端在线 → 消息投递到已死端点而丢失；反之若清理过度，又会把其他端的路由一并抹掉。规则：
     * <ol>
     *   <li>断开端所属<b>分组仍有活跃连接</b>（如同端顶替登录/重连，LoginProcess 已写入新 driver）→ 不动。</li>
     *   <li>该分组的 driver 属于<b>其他 Broker</b>（该端连在别的节点上）→ 不动，绝不跨节点清理。</li>
     *   <li>否则剔除该分组 driver；剔除后已无任何 driver → 整键删除，仍有其他端 → 写回并保留 TTL。</li>
     * </ol>
     * <b>注意</b>：不能用「本节点已无该用户连接」就整键删除——多端可能分连不同节点，那样会误删其他
     * 节点上仍在线端的路由。同理 brokerId 守卫不能用 {@code json.contains(brokerId)} 粗匹配：driver
     * 携带 brokerId 后，多节点的 id 会同时出现在同一份 json 里，粗匹配必然误判。
     */
    /**
     * 清理入口：以 CAS 重试取代分布式锁完成「GET → 改 drivers → SET/DEL」。
     *
     * <p>加锁版本一次清理需 5 次 Redis 往返（抢锁+GET+PTTL+写+放锁），且同用户争用时抢锁自旋，
     * 十万级连接风暴下会把清理队列打满。CAS 把校验与写入压进单条 Lua，往返降到 2 次；
     * 冲突说明期间有并发写入（通常是同端顶替登录），重读重算再试即可，语义与加锁等价。</p>
     */
    private void cleanupRedisRoute(String userId, String deviceType) {
        for (int attempt = 1; attempt <= MAX_CAS_ATTEMPTS; attempt++) {
            if (tryCleanupRedisRoute(userId, deviceType)) {
                return;
            }
        }
        // 重试仍冲突：说明该用户正被高频并发写入，此刻的清理意图很可能已被更新的登录取代。
        // 放弃并交由路由 TTL 兜底，与 Redis 抖动时的降级口径一致。
        long total = CAS_CONFLICT_GIVEUPS.incrementAndGet();
        if (total <= 10 || total % 1000 == 0) {
            log.warn("路由清理 CAS 持续冲突，交由 TTL 兜底: event=connect.route action=cleanup status=degraded userId={} device={} giveups={}",
                    userId, deviceType, total);
        }
    }

    /**
     * 单次清理尝试。
     *
     * @return true 表示本次意图已达成（含"无需改动"的各种提前返回）；false 表示 CAS 冲突需重试
     */
    private boolean tryCleanupRedisRoute(String userId, String deviceType) {
        String json = userRouteStore.readForUpdate(userId);
        if (!StringUtils.hasText(json)) {
            return true; // 已不存在，无需处理
        }

        // 断开端所属分组：若该分组仍有活跃连接（顶替登录/重连已注册新 driver），保持不动
        IMDeviceType dt = IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB);
        IMDeviceType.DeviceGroup group = dt.getGroup();
        if (userChannelMap.getChannel(userId, dt) != null) {
            log.debug("设备分组仍有活跃连接，保留 Redis driver: event=connect.route action=cleanup status=skipped userId={} group={} reason=active_channel_exists",
                    userId, group);
            return true;
        }

        IMRouteValue routeValue = RouteValueCodec.decode(json).orElse(null);
        if (routeValue == null) {
            // 新旧两种线格式都解析不了：保留只会让垃圾记录一直残留（下游读到即整表解析失败），删掉交由重登/心跳回填重建。
            // 不可解析的记录不可能被并发写方合并复用，删除仍走 CAS：期间若被重写成合法值则重试再判。
            log.warn("路由值无法解析，删除该记录: event=connect.route action=cleanup status=unparsable userId={} group={} payloadSize={}",
                    userId, group, json.length());
            return userRouteStore.compareAndSet(userId, json, UserRouteStore.DELETE, defaultRouteTtlMillis());
        }
        IMRouteValue.Driver driver = routeValue.getDrivers().get(group.name());
        if (driver == null) {
            return true; // 无该分组 driver，无需写回
        }
        // brokerId 守卫：该端连在其他节点上，与本次断开无关，绝不代其清理
        if (StringUtils.hasText(driver.brokerId()) && StringUtils.hasText(brokerId)
                && !brokerId.equals(driver.brokerId())) {
            log.debug("设备分组 driver 属于其他 Broker，跳过清理: event=connect.route action=cleanup status=skipped userId={} group={} ownerBroker={} currentBroker={}",
                    userId, group, driver.brokerId(), brokerId);
            return true;
        }

        routeValue.getDrivers().remove(group.name());

        if (routeValue.getDrivers().isEmpty()) {
            // 剔除后已无任何在线端 driver：仅当注册表未被并发改写时才删除
            if (!userRouteStore.compareAndSet(userId, json, UserRouteStore.DELETE, defaultRouteTtlMillis())) {
                return false;
            }
            log.debug("末端设备断开后删除 Redis 路由: event=connect.route action=cleanup status=deleted userId={} group={}",
                    userId, group);
            return true;
        }

        // 用户级 brokerId 是兼容字段；若它指向本节点而本节点已无 driver，改指向任一存活端所在节点，
        // 避免旧数据回退路径（allBrokerIds 的 fallback）指向死节点。
        if (StringUtils.hasText(brokerId) && brokerId.equals(routeValue.getBrokerId())) {
            routeValue.getDrivers().values().stream()
                    .map(IMRouteValue.Driver::brokerId)
                    .filter(StringUtils::hasText)
                    .findFirst()
                    .ifPresent(routeValue::setBrokerId);
        }

        // CAS 写回：脚本内保留原 TTL，取不到有效剩余 TTL 时以心跳周期兜底，杜绝写成永不过期的僵尸键
        if (!userRouteStore.compareAndSet(userId, json, JacksonUtil.toJSONString(routeValue), defaultRouteTtlMillis())) {
            return false;
        }
        log.debug("断开端 driver 剔除完成: event=connect.route action=cleanup status=success userId={} group={} remainingGroups={}",
                userId, group, routeValue.getDrivers().keySet());

        // 必须在写回之后：通知器要读到「已剔除该端」的注册表，否则其余端拉到的还是旧列表。
        // 上面所有 early return（分组仍活跃/属其他节点/无 driver）都不该通知——设备构成压根没变。
        // 「剔除后已无任何端」那支已提前 return：没人可通知了。
        // 也必须在 CAS 成功之后：写回失败会重试，此时通知会与最终状态不一致。
        deviceChangeNotifier.notifyDeviceChanged(userId, "logout");
        return true;
    }

    /** 路由键兜底 TTL（与 LoginProcess 写入口径一致，覆盖批处理和 Redis 短暂故障窗口）。 */
    private long defaultRouteTtlMillis() {
        return Math.max(1L, nettyProperties.getRouteTtlSeconds()) * 1000L;
    }

    // —— 监控指标：压测与线上都靠这几个数判断清理路径是否健康 ——

    /** 提交被拒次数（队列已满，退化为 TTL 兜底）。持续增长说明清理吞吐不足。 */
    public long getRejectedRouteCleanups() {
        return REJECTED_ROUTE_CLEANUPS.get();
    }

    /** 被合并的重复提交次数。风暴期间该值远大于实际执行次数属正常，说明合并在生效。 */
    public long getCoalescedRouteCleanups() {
        return COALESCED_ROUTE_CLEANUPS.get();
    }

    /** CAS 重试耗尽而放弃的次数。持续增长说明存在同用户高频并发写入。 */
    public long getCasConflictGiveups() {
        return CAS_CONFLICT_GIVEUPS.get();
    }

    /** 当前在途/待处理的清理键数量。这是队列压力的真实指标。 */
    public int getPendingCleanupCount() {
        return pendingCleanups.size();
    }

    /**
     * 安全获取 Channel 上绑定的用户 ID
     */
    public String getUserId(ChannelHandlerContext ctx) {
        return ctx != null ? ctx.channel().attr(USER_ID_ATTR).get() : null;
    }

    /**
     * 安全获取 Channel 上绑定的设备类型
     */
    public String getDeviceType(ChannelHandlerContext ctx) {
        return ctx != null ? ctx.channel().attr(DEVICE_TYPE_ATTR).get() : null;
    }
}
