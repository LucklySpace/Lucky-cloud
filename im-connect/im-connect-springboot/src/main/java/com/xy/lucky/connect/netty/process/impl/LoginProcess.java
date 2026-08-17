package com.xy.lucky.connect.netty.process.impl;


import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.process.WebsocketProcess;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.DeviceChangeNotifier;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.enums.SyncSlotsStoreMode;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Slf4j(topic = LogConstant.Login)
@Component
public class LoginProcess implements WebsocketProcess {

    private static final AttributeKey<String> USER_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // 用户登录时记录活跃数到redis 键前缀
    private static final String ACTIVE_USERS_PREFIX = "im:active:users:";

    // 「用户用过的设备槽」持久集合（供 im-message per-device 同步精确扇出）。长期保留、每次登录刷新。
    private static final String KNOWN_SLOTS_PREFIX = RedisKeys.Sync.KNOWN_SLOTS_PREFIX;
    private static final Duration KNOWN_SLOTS_TTL = Duration.ofDays(30);

    /**
     * 分桶「已知设备槽」原子并集 + 字段级 TTL：KEYS[1]=桶键；ARGV[1]=field(uid)；ARGV[2]=组名；ARGV[3]=ttlMillis。
     * value 是逗号连接的组名集；加组是<b>幂等并集</b>（Redis 单线程执行本脚本天然原子，多端并发登录各加各组不丢）。
     * {@code HSET} 会清字段既有 TTL，故每次登录都重设（对齐旧 SET 的每登录 EXPIRE 刷新）。
     */
    private static final DefaultRedisScript<Long> SLOTS_UNION_PEXPIRE = new DefaultRedisScript<>("""
            local cur = redis.call('HGET', KEYS[1], ARGV[1])
            if cur == false then cur = '' end
            local found = false
            for tok in string.gmatch(cur, '[^,]+') do
              if tok == ARGV[2] then found = true; break end
            end
            if not found then
              if cur == '' then cur = ARGV[2] else cur = cur .. ',' .. ARGV[2] end
              redis.call('HSET', KEYS[1], ARGV[1], cur)
            end
            redis.call('HPEXPIRE', KEYS[1], tonumber(ARGV[3]), 'FIELDS', 1, ARGV[1])
            return 1
            """, Long.class);

    @Value("${brokerId}")
    private String brokerId;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 已知设备槽存储档位（旧 SET / 新 Hash 分桶）。默认 SET_ONLY = 零变化。须与 im-message 侧同名配置一致。
     */
    @Value("${lucky.im.sync.slots.store-mode:SET_ONLY}")
    private SyncSlotsStoreMode slotsStoreMode = SyncSlotsStoreMode.SET_ONLY;

    @Autowired
    private UserChannelMap userChannelMap;

    @Autowired
    private NettyProperties nettyProperties;

    @Autowired
    private ChannelCleanupHelper cleanupHelper;

    @Autowired
    private DeviceChangeNotifier deviceChangeNotifier;

    @Autowired
    private UserRouteStore userRouteStore;


    /**
     * 用户登录处理逻辑
     * 1. 解析设备类型
     * 2. 处理同组设备冲突（踢出旧连接）
     * 3. 绑定本地 Channel 映射
     * 4. 同步更新 Redis 注册信息
     * 5. 响应客户端并记录日活
     */
    @Override
    public void process(ChannelHandlerContext ctx, IMessageWrap sendInfo) throws Exception {
        if (!ctx.channel().isActive()) {
            return;
        }
        String userId = ctx.channel().attr(USER_ATTR).get();
        IMDeviceType imDeviceType = resolveDeviceType(ctx, sendInfo);

        log.debug("开始处理用户登录: event=connect.login action=bind status=start userId={} deviceType={} deviceGroup={} channelId={}",
                userId, imDeviceType.getType(), imDeviceType.getGroup(), ctx.channel().id().asShortText());

        // 1. 处理同组冲突并绑定 Channel
        // UserChannelMap.addChannel 内部已处理本地同组互斥逻辑
        userChannelMap.addChannel(userId, ctx.channel(), imDeviceType);

        if (!ctx.channel().isActive()) {
            userChannelMap.removeByChannel(ctx.channel());
            return;
        }

        // 2. 更新 Redis 全局注册信息（支持多端在线状态同步）
        updateRedisRegistration(ctx, userId, imDeviceType);

        // 2.1 记录「用过的设备槽」到持久集合：离线用户不在在线注册表里，per-device 同步据此只扇出到用户真有的槽，
        //     避免每条离线消息都扇到全部 3 槽（群聊写放大）。与登录主链路解耦、吞异常。
        recordKnownDeviceSlot(userId, imDeviceType.getGroup());

        // Redis 写入期间连接可能已断开；此补偿任务排在本次写入之后，避免留下僵尸路由。
        if (!ctx.channel().isActive()) {
            userChannelMap.removeByChannel(ctx.channel());
            cleanupHelper.cleanupRouteAsync(userId, imDeviceType.getType());
            return;
        }

        // 3. 构建并返回成功消息
        sendLoginSuccessResponse(ctx, sendInfo, imDeviceType);

        // 4. 异步记录日活统计
        addActiveUser(userId);

        // 5. 告知本人其余在线端「设备列表变了」（含本端：它刚登录，顺带拿到完整列表）。
        //    放在注册与响应之后：通知器要读到已写入本端 driver 的注册表。
        deviceChangeNotifier.notifyDeviceChanged(userId, "login");

        if (log.isDebugEnabled()) {
            log.debug("用户登录处理完成: event=connect.login action=bind status=success userId={} deviceGroup={} deviceType={} channelId={}",
                    userId, imDeviceType.getGroup(), imDeviceType.getType(), ctx.channel().id().asShortText());
        }
    }

    /**
     * 解析设备类型
     */
    private IMDeviceType resolveDeviceType(ChannelHandlerContext ctx, IMessageWrap sendInfo) {
        String type = StringUtils.hasText(sendInfo.getDeviceType())
                ? sendInfo.getDeviceType()
                : ctx.channel().attr(DEVICE_ATTR).get();
        return IMDeviceType.ofOrDefault(type, IMDeviceType.WEB);
    }

    /**
     * 同步更新 Redis 注册信息：本端 driver 经 {@link UserRouteStore#upsertDrivers} 合并写入（读→改→CAS，
     * 旧线格式回退解析、不可解析显式覆盖），灰度期由 write-mode 决定写旧 String 键 / 新 Hash 桶 / 双写。
     * <p>登录时刻同时记到连接的心跳状态上：心跳发现 Hash 侧路由字段缺失时据此原样回填 driver（见 RouteBackfiller）。
     */
    private void updateRedisRegistration(ChannelHandlerContext ctx, String userId, IMDeviceType deviceType) {
        long ttlMillis = Math.max(1L, nettyProperties.getRouteTtlSeconds()) * 1000L;
        long loginAt = System.currentTimeMillis();
        ConnectionHeartbeatState state = ctx.channel().attr(AuthHandler.HEARTBEAT_STATE_ATTR).get();
        if (state != null) {
            state.loginAtMillis(loginAt);
        }
        userRouteStore.upsertDrivers(userId, brokerId,
                Map.of(deviceType.getGroup().name(), new IMRouteValue.Driver(deviceType.getType(), brokerId, String.valueOf(loginAt))),
                ttlMillis);
    }

    /**
     * 记录用户「用过的设备槽」到持久集合，供 im-message per-device 同步精确扇出。
     * 与在线注册表不同：这里长期保留（{@link #KNOWN_SLOTS_TTL}、每次登录刷新），因为离线用户不在注册表里、
     * 无法据其判断该用户有哪些端。吞异常：绝不因这条元数据写失败而影响登录主链路；per-device 未开启时只写不读、无副作用。
     */
    private void recordKnownDeviceSlot(String userId, IMDeviceType.DeviceGroup group) {
        try {
            if (slotsStoreMode.writesLegacy()) {
                String key = KNOWN_SLOTS_PREFIX + userId;
                stringRedisTemplate.opsForSet().add(key, group.name());
                stringRedisTemplate.expire(key, KNOWN_SLOTS_TTL);
            }
            if (slotsStoreMode.writesHash()) {
                // 分桶：原子并集入桶 + 字段级 TTL（详见 SLOTS_UNION_PEXPIRE / RedisKeys.Sync.knownSlotsBucketKey）
                stringRedisTemplate.execute(SLOTS_UNION_PEXPIRE,
                        Collections.singletonList(RedisKeys.Sync.knownSlotsBucketKey(userId)),
                        userId, group.name(), Long.toString(KNOWN_SLOTS_TTL.toMillis()));
            }
        } catch (Exception e) {
            log.warn("记录已知设备槽失败: event=connect.login action=record-device-slot status=degraded userId={} deviceGroup={} reason={}",
                    userId, group, e.getMessage(), e);
        }
    }

    /**
     * 构建并返回成功消息
     */
    private void sendLoginSuccessResponse(ChannelHandlerContext ctx, IMessageWrap sendInfo, IMDeviceType deviceType) {
        Map<String, String> metadata = new HashMap<>();
        metadata.put("platform", deviceType.getGroup().name());
        metadata.put("deviceType", deviceType.getType());
        metadata.put("brokerId", brokerId);

        sendInfo.setCode(IMessageType.REGISTER_SUCCESS.getCode())
                .setMessage("登录成功")
                .setToken(null)
                .setMetadata(metadata)
                .setDeviceType(deviceType.getType());

        MessageUtils.send(ctx, sendInfo);
    }

    /**
     * 使用 HyperLogLog 存储日活跃用户
     */
    public void addActiveUser(String userId) {
        String key = ACTIVE_USERS_PREFIX + LocalDate.now().format(DATE_FORMATTER);
        stringRedisTemplate.opsForHyperLogLog().add(key, userId);
        stringRedisTemplate.expire(key, java.time.Duration.ofDays(30));
    }

}
