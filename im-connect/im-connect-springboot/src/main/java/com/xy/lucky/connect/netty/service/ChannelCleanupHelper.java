package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.redis.UserRouteLock;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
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

    @Autowired
    private DeviceChangeNotifier deviceChangeNotifier;

    @Value("${brokerId}")
    private String brokerId;

    @Resource
    private UserChannelMap userChannelMap;

    @Resource
    private NettyProperties nettyProperties;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private UserRouteLock userRouteLock;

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
        try {
            routeCleanupExecutor.execute(() -> cleanupRedisRouteSafely(userId, deviceType));
        } catch (RejectedExecutionException rejected) {
            long total = REJECTED_ROUTE_CLEANUPS.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("Redis 路由清理队列已满，交由 TTL 兜底: event=connect.route action=cleanup-submit status=degraded rejected={} userId={}",
                        total, userId);
            }
        }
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
    private void cleanupRedisRoute(String userId, String deviceType) {
        // per-user 锁串行化清理时的「GET→改 drivers→SET/DEL」，与登录写入互斥，避免并发丢/错删 driver
        userRouteLock.runExclusive(userId, () -> cleanupRedisRouteLocked(userId, deviceType));
    }

    private void cleanupRedisRouteLocked(String userId, String deviceType) {
        String routeKey = IMConstant.USER_CACHE_PREFIX + userId;

        String json = stringRedisTemplate.opsForValue().get(routeKey);
        if (!StringUtils.hasText(json)) {
            return; // 已不存在，无需处理
        }

        // 断开端所属分组：若该分组仍有活跃连接（顶替登录/重连已注册新 driver），保持不动
        IMDeviceType dt = IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB);
        IMDeviceType.DeviceGroup group = dt.getGroup();
        if (userChannelMap.getChannel(userId, dt) != null) {
            log.debug("设备分组仍有活跃连接，保留 Redis driver: event=connect.route action=cleanup status=skipped userId={} group={} reason=active_channel_exists",
                    userId, group);
            return;
        }

        IMRegisterUser registerUser = JacksonUtil.parseObject(json, IMRegisterUser.class);
        if (registerUser == null || registerUser.getDrivers() == null) {
            return;
        }
        IMRegisterUser.Driver driver = registerUser.getDrivers().get(group.name());
        if (driver == null) {
            return; // 无该分组 driver，无需写回
        }
        // brokerId 守卫：该端连在其他节点上，与本次断开无关，绝不代其清理
        if (StringUtils.hasText(driver.brokerId()) && StringUtils.hasText(brokerId)
                && !brokerId.equals(driver.brokerId())) {
            log.debug("设备分组 driver 属于其他 Broker，跳过清理: event=connect.route action=cleanup status=skipped userId={} group={} ownerBroker={} currentBroker={}",
                    userId, group, driver.brokerId(), brokerId);
            return;
        }

        registerUser.getDrivers().remove(group.name());

        if (registerUser.getDrivers().isEmpty()) {
            // 剔除后已无任何在线端 driver：直接删除
            stringRedisTemplate.delete(routeKey);
            log.debug("末端设备断开后删除 Redis 路由: event=connect.route action=cleanup status=deleted userId={} group={}",
                    userId, group);
            return;
        }

        // 用户级 brokerId 是兼容字段；若它指向本节点而本节点已无 driver，改指向任一存活端所在节点，
        // 避免旧数据回退路径（allBrokerIds 的 fallback）指向死节点。
        if (StringUtils.hasText(brokerId) && brokerId.equals(registerUser.getBrokerId())) {
            registerUser.getDrivers().values().stream()
                    .map(IMRegisterUser.Driver::brokerId)
                    .filter(StringUtils::hasText)
                    .findFirst()
                    .ifPresent(registerUser::setBrokerId);
        }

        // 保留原 TTL 写回；取不到有效剩余 TTL 时以心跳周期兜底，杜绝写成永不过期的僵尸键
        Long remain = stringRedisTemplate.getExpire(routeKey);
        long ttlSeconds = (remain != null && remain > 0) ? remain : defaultRouteTtlSeconds();
        stringRedisTemplate.opsForValue().set(routeKey, JacksonUtil.toJSONString(registerUser), Duration.ofSeconds(ttlSeconds));
        log.debug("断开端 driver 剔除完成: event=connect.route action=cleanup status=success userId={} group={} remainingGroups={}",
                userId, group, registerUser.getDrivers().keySet());

        // 必须在写回之后：通知器要读到「已剔除该端」的注册表，否则其余端拉到的还是旧列表。
        // 上面所有 early return（分组仍活跃/属其他节点/无 driver）都不该通知——设备构成压根没变。
        // 「剔除后已无任何端」那支已提前 return：没人可通知了。
        deviceChangeNotifier.notifyDeviceChanged(userId, "logout");
    }

    /** 路由键兜底 TTL（与 LoginProcess 写入口径一致，覆盖批处理和 Redis 短暂故障窗口）。 */
    private long defaultRouteTtlSeconds() {
        return Math.max(1L, nettyProperties.getRouteTtlSeconds());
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
