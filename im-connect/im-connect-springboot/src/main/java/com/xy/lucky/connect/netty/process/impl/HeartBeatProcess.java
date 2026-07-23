package com.xy.lucky.connect.netty.process.impl;


import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.process.WebsocketProcess;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.EnumMap;
import java.util.Map;

@Slf4j(topic = LogConstant.HeartBeat)
@Component
public class HeartBeatProcess implements WebsocketProcess {

    private static final AttributeKey<String> USER_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);

    @Value("${lucky.im.connect.auth.tokenExpired:3}")
    private Integer tokenExpired;

    private final RouteHeartbeatBatcher routeHeartbeatBatcher;
    private final Map<IMDeviceType, Map<String, String>> heartbeatMetadata = new EnumMap<>(IMDeviceType.class);

    @Value("${brokerId:}")
    private String brokerId;

    public HeartBeatProcess(RouteHeartbeatBatcher routeHeartbeatBatcher) {
        this.routeHeartbeatBatcher = routeHeartbeatBatcher;
    }

    @PostConstruct
    void initializeMetadata() {
        for (IMDeviceType deviceType : IMDeviceType.values()) {
            Map<String, String> metadata = new java.util.HashMap<>(3);
            metadata.put("platform", deviceType.getGroup().name());
            metadata.put("deviceType", deviceType.getType());
            if (StringUtils.hasText(brokerId)) {
                metadata.put("brokerId", brokerId);
            }
            heartbeatMetadata.put(deviceType, Map.copyOf(metadata));
        }
    }

    @Override
    public void process(ChannelHandlerContext ctx, IMessageWrap sendInfo) {
        String token = sendInfo.getToken();
        String userId = ctx.channel().attr(USER_ATTR).get();
        String deviceTypeStr = ctx.channel().attr(DEVICE_ATTR).get();
        if (StringUtils.hasText(token)) {
            if (!JwtUtil.validateAccessToken(token)) {
                log.warn("心跳处理失败：令牌无效或已过期");
                ctx.close();
                return;
            }
            String tokenUserId = JwtUtil.getUsername(token);
            if (StringUtils.hasText(userId) && !userId.equals(tokenUserId)) {
                log.warn("心跳处理失败：令牌用户与连接身份不一致");
                ctx.close();
                return;
            }
            if (!StringUtils.hasText(userId)) {
                userId = tokenUserId;
            }
        }
        if (!StringUtils.hasText(userId)) {
            log.warn("心跳处理失败：未识别的用户身份");
            ctx.close();
            return;
        }
        IMDeviceType deviceType = IMDeviceType.ofOrDefault(deviceTypeStr, IMDeviceType.WEB);
        Integer code = IMessageType.HEART_BEAT_PONG.getCode();
        String message = "心跳成功";
        ConnectionHeartbeatState state = ctx.channel().attr(AuthHandler.HEARTBEAT_STATE_ATTR).get();
        if (StringUtils.hasText(token) && tokenExpired != null && tokenExpired > 0
                && tokenNeedsRefresh(state, token, tokenExpired)) {
            code = IMessageType.REFRESH_TOKEN.getCode();
            message = "token 即将过期，请及时刷新";
        }
        sendInfo.setCode(code)
                .setMessage(message)
                .setToken(null)
                .setDeviceType(deviceType.getType())
                .setMetadata(heartbeatMetadata.get(deviceType));
        MessageUtils.send(ctx, sendInfo);
        routeHeartbeatBatcher.refresh(state == null ? null : state.routeKey());
        log.debug("心跳成功: userId={}, group={}, type={}", userId, deviceType.getGroup(), deviceType.getType());
    }

    boolean tokenNeedsRefresh(ConnectionHeartbeatState state, String token, int thresholdMinutes) {
        long now = System.currentTimeMillis();
        long thresholdMillis = java.util.concurrent.TimeUnit.MINUTES.toMillis(thresholdMinutes);
        long expiresAt = state == null ? 0L : state.tokenExpiresAtMillis();
        // 绝大多数心跳只做两次 long 比较。仅首次或进入刷新窗口后才解析 JWT；若客户端已换新 token，
        // 解析出的更晚过期时间会更新缓存，后续心跳重新回到常数时间路径。
        if (expiresAt <= 0L || expiresAt - now <= thresholdMillis) {
            try {
                java.util.Date parsed = JwtUtil.getExpiresAt(token);
                expiresAt = parsed == null ? 0L : parsed.getTime();
                if (state != null && expiresAt > 0L) {
                    state.tokenExpiresAtMillis(expiresAt);
                }
            } catch (Exception e) {
                log.debug("心跳 token 过期时间解析失败，按需要刷新处理");
                expiresAt = 0L;
            }
        }
        return expiresAt <= 0L || expiresAt - now <= thresholdMillis;
    }
}
