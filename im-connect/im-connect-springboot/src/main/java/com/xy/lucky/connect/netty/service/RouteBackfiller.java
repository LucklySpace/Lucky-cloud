package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMRouteValue;
import io.netty.channel.Channel;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 心跳路由回填：心跳续期（{@code HEXPIRE}）发现 Hash 侧<b>没有</b>该用户的路由字段时，从本节点在线连接
 * 重建 driver 并经 {@link UserRouteStore#upsertDrivers} 补写完整值。
 *
 * <p>为什么会缺：write-mode 从 {@code STRING_ONLY} 切到含 Hash 的档位后，切换<b>之前</b>登录的连接只在
 * 旧 String 键里有路由，Hash 里没有；它们不重登就永远进不了 Hash——步骤 3（{@code HASH_ONLY}）一旦切读，
 * 这些在线用户就"隐身"。回填让 Hash 在一个心跳周期内自然收敛，是切到步骤 3 的前置条件。
 * 同理也接住 Redis 故障/误删导致的路由丢失。
 *
 * <p>回填的是<b>本节点</b>该用户的全部 driver（每端 loginTime 取连接上记录的登录时刻，见
 * {@link ConnectionHeartbeatState#loginAtMillis()}），他节点的端由各自心跳回填、经 CAS 合并互不覆盖。
 * 同用户在途只跑一份；执行器满时放弃，下个心跳周期自然重试。
 */
@Slf4j(topic = LogConstant.HeartBeat)
@Component
public class RouteBackfiller {

    private final AtomicLong backfilled = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    /** 在途回填的 userId：同用户多端/多次心跳的 miss 合并成一次。 */
    private final Set<String> inflight = ConcurrentHashMap.newKeySet();

    @Value("${brokerId}")
    private String brokerId;

    @Autowired
    private UserChannelMap userChannelMap;

    @Autowired
    private UserRouteStore userRouteStore;

    @Autowired
    private NettyProperties nettyProperties;

    /** 测试默认同步执行；Spring 运行时复用有界的路由清理线程池（同为 Redis 维护类任务）。 */
    @Resource(name = "routeCleanupExecutor")
    private Executor executor = Runnable::run;

    /**
     * 心跳批处理线程调用；绝不在此阻塞 Redis——排队交给有界执行器，满了记数放弃。
     */
    public void backfillAsync(String userId) {
        if (userId == null || !inflight.add(userId)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    backfill(userId);
                } catch (RuntimeException e) {
                    log.warn("心跳路由回填失败，等待下个心跳重试: event=connect.route action=backfill status=degraded userId={} reason={}",
                            userId, e.getMessage());
                } finally {
                    inflight.remove(userId);
                }
            });
        } catch (RejectedExecutionException full) {
            inflight.remove(userId);
            long total = rejected.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("心跳路由回填执行器已满，等待下个心跳重试: event=connect.route action=backfill status=degraded rejected={} userId={}",
                        total, userId);
            }
        }
    }

    /** 从本节点在线连接重建该用户的 driver 集并合并写入；本节点已无该用户连接则不写（交由清理/TTL）。 */
    void backfill(String userId) {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        for (Channel channel : userChannelMap.getChannelsByUser(userId)) {
            if (!channel.isActive()) {
                continue;
            }
            IMDeviceType deviceType = IMDeviceType.ofOrDefault(
                    channel.attr(AuthHandler.DEVICE_TYPE_ATTR).get(), IMDeviceType.WEB);
            ConnectionHeartbeatState state = channel.attr(AuthHandler.HEARTBEAT_STATE_ATTR).get();
            long loginAt = state != null && state.loginAtMillis() > 0 ? state.loginAtMillis() : System.currentTimeMillis();
            drivers.put(deviceType.getGroup().name(),
                    new IMRouteValue.Driver(deviceType.getType(), brokerId, String.valueOf(loginAt)));
        }
        if (drivers.isEmpty()) {
            return;
        }
        long ttlMillis = Math.max(1L, nettyProperties.getRouteTtlSeconds()) * 1000L;
        userRouteStore.upsertDrivers(userId, brokerId, drivers, ttlMillis);
        backfilled.incrementAndGet();
        log.debug("心跳路由回填完成: event=connect.route action=backfill status=success userId={} groups={}",
                userId, drivers.keySet());
    }

    /** 累计回填成功次数（监控/诊断）。切换 write-mode 后应先冲高再归零；持续增长说明路由在被反复清掉。 */
    public long getBackfilled() {
        return backfilled.get();
    }

    /** 因执行器已满而放弃的次数。 */
    public long getRejected() {
        return rejected.get();
    }
}
