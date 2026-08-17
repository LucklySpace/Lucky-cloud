package com.xy.lucky.connect.channel;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.domain.UserChannel;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;


/**
 * 用户 -> 多设备Channel 管理
 * - 同组设备互斥 IMDeviceType.isConflicting 决定
 * - 新连接会替换冲突或相同类型的旧连接并优雅关闭旧连接 * - Channel.closeFuture 注册幂等清理
 */
@Slf4j(topic = LogConstant.Channel)
@Component
public class UserChannelMap {

    private static final AttributeKey<String> USER_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);

    // 用户 -> 多设备映射
    private final ConcurrentHashMap<String, UserChannel> userChannels = new ConcurrentHashMap<>();
    private final LongAdder totalConnections = new LongAdder();

    @Resource
    private NettyProperties nettyProperties;

    /**
     * 添加并绑定用户通道
     *
     * @param userId     用户ID
     * @param ch         Netty Channel
     * @param deviceType 设备类型
     */
    public void addChannel(String userId, Channel ch, IMDeviceType deviceType) {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(ch, "channel cannot be null");

        final IMDeviceType dt = deviceType == null ? IMDeviceType.WEB : deviceType;
        final IMDeviceType.DeviceGroup group = dt.getGroup();

        if (log.isDebugEnabled()) {
            log.debug("尝试绑定用户通道: userId={}, group={}, type={}", userId, group, dt.getType());
        }

        // 1. 在 Channel 上打标签，便于后续清理和诊断。
        //    同一 channel 重复登录换了设备分组/用户：标签一旦改写，closeFuture/removeByChannel 只会按新标签清理，
        //    旧槽里的引用就成了死引用（该组永远"在线"、真正的新连接被误踢）。故改写前先按旧标签把它移出旧槽。
        if (isRebinding(ch, userId, group)) {
            removeByChannel(ch);
        }
        ch.attr(USER_ATTR).set(userId);
        ch.attr(DEVICE_ATTR).set(dt.getType());

        final boolean singleDevice = Boolean.FALSE.equals(nettyProperties.getMultiDeviceEnabled());
        // 被顶替、需要踢下线的旧连接。仅在原子区内收集，网络写在原子区外执行，避免占用桶锁。
        final List<KickTarget> toKick = new ArrayList<>();

        // 2. 原子地“获取或创建 + 替换本组连接（并按需单点登录清理其他组）”。
        //    与 removeByChannel/removeChannel 的 compute 共享同一 key 桶锁，
        //    杜绝“新连接被写入已被移除的 IMUserChannel（孤儿）导致用户误判离线”的竞态。
        userChannels.compute(userId, (k, im) -> {
            if (im == null) {
                im = new UserChannel();
            }
            int before = im.size();

            Channel existing = im.get(group);
            if (existing != null && existing != ch) {
                toKick.add(new KickTarget(existing, group, "同类型设备登录，您已被强制下线"));
            }

            if (singleDevice) {
                im.removeOtherGroups(group, (removedGroup, removedChannel) -> {
                    if (removedChannel != ch) {
                        toKick.add(new KickTarget(removedChannel, removedGroup,
                                "账号在其他端登录，您已被强制下线"));
                    }
                });
            }

            im.put(group, ch);
            totalConnections.add(im.size() - before);
            return im;
        });

        // 3. 在锁外优雅踢下线被顶替的旧连接
        for (KickTarget target : toKick) {
            log.debug("触发互斥踢人: userId={}, group={}", userId, target.group());
            safeKickAndClose(userId, target.channel(), target.group(), target.reason());
        }

        // 4. 注册资源回收监听
        ch.closeFuture().addListener(future -> removeByChannel(ch));

        if (log.isDebugEnabled()) {
            log.debug("用户通道绑定成功: userId={}, group={}, type={}", userId, group, dt.getType());
        }
    }

    /**
     * 待踢下线目标（旧连接 + 原因），仅用于把网络写移出原子区。
     */
    private record KickTarget(Channel channel, IMDeviceType.DeviceGroup group, String reason) {
    }

    /** channel 已绑定过且这次登录换了用户或设备分组（同组重登不算，put 会原地覆盖）。 */
    private static boolean isRebinding(Channel ch, String userId, IMDeviceType.DeviceGroup group) {
        String previousUser = ch.attr(USER_ATTR).get();
        String previousType = ch.attr(DEVICE_ATTR).get();
        if (previousUser == null || previousType == null) {
            return false;
        }
        return !previousUser.equals(userId)
                || IMDeviceType.getDeviceGroupOrDefault(previousType, IMDeviceType.DeviceGroup.WEB) != group;
    }

    /**
     * 获取用户在特定设备分组上的 Channel
     */
    public Channel getChannel(String userId, IMDeviceType deviceType) {
        if (userId == null || deviceType == null) return null;
        UserChannel im = userChannels.get(userId);
        if (im == null) return null;
        return im.get(deviceType.getGroup());
    }

    /**
     * 获取用户所有在线Channel
     */
    public Collection<Channel> getChannelsByUser(String userId) {
        if (userId == null) return Collections.emptyList();
        UserChannel im = userChannels.get(userId);
        if (im == null) return Collections.emptyList();

        return im.snapshot();
    }

    /**
     * 获取用户在指定设备分组上的在线 Channel（至多一条，因每组互斥）。
     * 用于 per-device 同步批「按槽推」：只把该批投给对应设备槽的通道。
     */
    public Collection<Channel> getChannelsByUserAndGroup(String userId, IMDeviceType.DeviceGroup group) {
        if (userId == null || group == null) return Collections.emptyList();
        UserChannel im = userChannels.get(userId);
        if (im == null) return Collections.emptyList();
        Channel channel = im.get(group);
        return channel == null ? Collections.emptyList() : List.of(channel);
    }

    /**
     * 移除用户特定分组的通道
     */
    public void removeChannel(String userId, String deviceTypeStr, boolean close) {
        if (userId == null || deviceTypeStr == null) return;

        IMDeviceType dt = IMDeviceType.ofOrDefault(deviceTypeStr, IMDeviceType.WEB);
        Channel[] removedHolder = new Channel[1];

        // 原子移除本组连接，并在为空时同锁内清除用户键，避免与 addChannel 的孤儿竞态
        userChannels.compute(userId, (k, im) -> {
            if (im == null) return null;
            removedHolder[0] = im.remove(dt.getGroup());
            if (removedHolder[0] != null) {
                totalConnections.decrement();
            }
            return im.isEmpty() ? null : im;
        });

        if (removedHolder[0] != null && close) {
            removedHolder[0].close();
        }
    }

    /**
     * 根据 Channel 实例清理资源 (通常由closeFuture 触发)
     */
    public void removeByChannel(Channel channel) {
        if (channel == null) return;
        String userId = channel.attr(USER_ATTR).get();
        String type = channel.attr(DEVICE_ATTR).get();

        if (userId != null && type != null) {
            IMDeviceType.DeviceGroup group = IMDeviceType.getDeviceGroupOrDefault(type, IMDeviceType.DeviceGroup.WEB);
            // 原子清理：同一 key 桶锁内“按 Channel 身份幂等移除本组 + 为空清除用户键”，
            // 与 addChannel 的 compute 互斥，避免误删新连接或产生孤儿映射
            userChannels.compute(userId, (k, im) -> {
                if (im == null) return null;
                // 只有 Map 中的 Channel 就是当前关闭的这条时才移除，防止误删新连接
                if (im.removeIfSame(group, channel) != null) {
                    totalConnections.decrement();
                }
                return im.isEmpty() ? null : im;
            });
            if (log.isDebugEnabled()) {
                log.debug("已清理离线通道: userId={}, type={}, group={}", userId, type, group);
            }
        }
    }

    /**
     * 优雅地向旧连接发送踢人指令并关闭
     */
    private void safeKickAndClose(String userId, Channel ch, IMDeviceType.DeviceGroup group, String reason) {
        if (!ch.isActive()) return;

        try {
            IMessageWrap<Object> kickMsg = new IMessageWrap<>()
                    .setCode(IMessageType.FORCE_LOGOUT.getCode())
                    .setMessage(reason);

            // 发送消息并添加监听器，消息发送完成后关闭连接
            ch.writeAndFlush(kickMsg).addListener(future -> {
                log.debug("踢人指令已送达，关闭旧连接: userId={}, group={}", userId, group);
                ch.close();
            });
        } catch (Exception e) {
            log.error("发送踢人消息异常 userId={}, group={}", userId, group, e);
            ch.close();
        }
    }

    public int getOnlineUserCount() {
        return userChannels.size();
    }

// --- 统计相关的简易方法---

    public int getTotalConnectionCount() {
        return totalConnections.intValue();
    }
}
