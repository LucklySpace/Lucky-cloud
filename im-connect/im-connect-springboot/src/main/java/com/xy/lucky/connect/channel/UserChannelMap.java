package com.xy.lucky.connect.channel;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.domain.IMUserChannel;
import com.xy.lucky.connect.domain.IMUserChannel.UserChannel;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;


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
    private final ConcurrentHashMap<String, IMUserChannel> userChannels = new ConcurrentHashMap<>();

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

        // 1. 在 Channel 上打标签，便于后续清理和诊断
        ch.attr(USER_ATTR).set(userId);
        ch.attr(DEVICE_ATTR).set(dt.getType());

        final boolean singleDevice = Boolean.FALSE.equals(nettyProperties.getMultiDeviceEnabled());
        // 直接持有 Channel，按引用身份比较（一条连接 = 一个稳定 Channel 对象）：
        // 省去每连接一个 ~64 字符 asLongText() 字符串的分配与存储，仅存引用。
        final UserChannel newUc = new UserChannel(dt, group, ch);
        // 被顶替、需要踢下线的旧连接。仅在原子区内收集，网络写在原子区外执行，避免占用桶锁。
        final List<KickTarget> toKick = new ArrayList<>();

        // 2. 原子地“获取或创建 + 替换本组连接（并按需单点登录清理其他组）”。
        //    与 removeByChannel/removeChannel 的 compute 共享同一 key 桶锁，
        //    杜绝“新连接被写入已被移除的 IMUserChannel（孤儿）导致用户误判离线”的竞态。
        userChannels.compute(userId, (k, im) -> {
            if (im == null) {
                im = new IMUserChannel(userId, new ConcurrentHashMap<>());
            }
            Map<IMDeviceType.DeviceGroup, UserChannel> map = im.getUserChannelMap();

            UserChannel existing = map.get(group);
            if (existing != null && existing.getChannel() != ch) {
                toKick.add(new KickTarget(existing, "同类型设备登录，您已被强制下线"));
            }

            if (singleDevice) {
                map.forEach((g, uc) -> {
                    if (g != group && uc.getChannel() != ch) {
                        toKick.add(new KickTarget(uc, "账号在其他端登录，您已被强制下线"));
                    }
                });
                map.keySet().removeIf(g -> g != group);
            }

            map.put(group, newUc);
            return im;
        });

        // 3. 在锁外优雅踢下线被顶替的旧连接
        for (KickTarget target : toKick) {
            log.debug("触发互斥踢人: userId={}, group={}", userId, target.uc().getGroup());
            safeKickAndClose(userId, target.uc(), target.reason());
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
    private record KickTarget(UserChannel uc, String reason) {
    }

    /**
     * 获取用户在特定设备分组上的 Channel
     */
    public Channel getChannel(String userId, IMDeviceType deviceType) {
        if (userId == null || deviceType == null) return null;
        IMUserChannel im = userChannels.get(userId);
        if (im == null) return null;
        UserChannel uc = im.getUserChannelMap().get(deviceType.getGroup());
        return uc != null ? uc.getChannel() : null;
    }

    /**
     * 获取用户所有在线Channel
     */
    public Collection<Channel> getChannelsByUser(String userId) {
        if (userId == null) return Collections.emptyList();
        IMUserChannel im = userChannels.get(userId);
        if (im == null) return Collections.emptyList();

        return im.getUserChannelMap().values().stream()
                .map(UserChannel::getChannel)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * 移除用户特定分组的通道
     */
    public void removeChannel(String userId, String deviceTypeStr, boolean close) {
        if (userId == null || deviceTypeStr == null) return;

        IMDeviceType dt = IMDeviceType.ofOrDefault(deviceTypeStr, IMDeviceType.WEB);
        UserChannel[] removedHolder = new UserChannel[1];

        // 原子移除本组连接，并在为空时同锁内清除用户键，避免与 addChannel 的孤儿竞态
        userChannels.compute(userId, (k, im) -> {
            if (im == null) return null;
            removedHolder[0] = im.getUserChannelMap().remove(dt.getGroup());
            return im.getUserChannelMap().isEmpty() ? null : im;
        });

        if (removedHolder[0] != null && close && removedHolder[0].getChannel() != null) {
            removedHolder[0].getChannel().close();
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
                UserChannel uc = im.getUserChannelMap().get(group);
                // 只有 Map 中的 Channel 就是当前关闭的这条时才移除，防止误删新连接
                if (uc != null && uc.getChannel() == channel) {
                    im.getUserChannelMap().remove(group);
                }
                return im.getUserChannelMap().isEmpty() ? null : im;
            });
            if (log.isDebugEnabled()) {
                log.debug("已清理离线通道: userId={}, type={}, group={}", userId, type, group);
            }
        }
    }

    /**
     * 优雅地向旧连接发送踢人指令并关闭
     */
    private void safeKickAndClose(String userId, UserChannel oldUc, String reason) {
        Channel ch = oldUc.getChannel();
        if (ch == null || !ch.isActive()) return;

        try {
            IMessageWrap<Object> kickMsg = new IMessageWrap<>()
                    .setCode(IMessageType.FORCE_LOGOUT.getCode())
                    .setMessage(reason);

            // 发送消息并添加监听器，消息发送完成后关闭连接
            ch.writeAndFlush(kickMsg).addListener(future -> {
                log.debug("踢人指令已送达，关闭旧连接: userId={}, group={}", userId, oldUc.getGroup());
                ch.close();
            });
        } catch (Exception e) {
            log.error("发送踢人消息异常 userId={}, group={}", userId, oldUc.getGroup(), e);
            ch.close();
        }
    }

    public int getOnlineUserCount() {
        return userChannels.size();
    }

// --- 统计相关的简易方法---

    public int getTotalConnectionCount() {
        return userChannels.values().stream().mapToInt(im -> im.getUserChannelMap().size()).sum();
    }
}

