package com.xy.lucky.connect.netty.process.impl;


import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.netty.process.WebsocketProcess;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

@Slf4j(topic = LogConstant.HeartBeat)
@Component
public class HeartBeatProcess implements WebsocketProcess {

    private static final AttributeKey<String> USER_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);

    /** 心跳令牌全量验签的复验间隔：同一 token 在此窗口内且未过期时跳过验签（签名不变、无状态验证→零安全降级）。 */
    private static final long TOKEN_REVALIDATE_INTERVAL_MS = 60_000L;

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
        ConnectionHeartbeatState state = ctx.channel().attr(AuthHandler.HEARTBEAT_STATE_ATTR).get();
        if (StringUtils.hasText(token)) {
            // 同 token 在复验窗口内且未过期则跳过全量验签(无状态验证、签名不变→零降级)与 JWT 解析；仅 token 变化/窗口到期才全量验签
            String tokenUserId = trustedUserIdOrValidate(state, token, System.currentTimeMillis());
            if (tokenUserId == null) {
                log.warn("心跳处理失败: event=connect.heartbeat action=validate-token status=failed channelId={} reason=invalid_or_expired",
                        ctx.channel().id().asShortText());
                ctx.close();
                return;
            }
            if (StringUtils.hasText(userId) && !userId.equals(tokenUserId)) {
                log.warn("心跳处理失败: event=connect.heartbeat action=validate-token status=failed channelId={} userId={} tokenUserId={} reason=user_mismatch",
                        ctx.channel().id().asShortText(), userId, tokenUserId);
                ctx.close();
                return;
            }
            if (!StringUtils.hasText(userId)) {
                userId = tokenUserId;
            }
        }
        if (!StringUtils.hasText(userId)) {
            log.warn("心跳处理失败: event=connect.heartbeat action=identify status=failed channelId={} reason=missing_user",
                    ctx.channel().id().asShortText());
            ctx.close();
            return;
        }
        IMDeviceType deviceType = IMDeviceType.ofOrDefault(deviceTypeStr, IMDeviceType.WEB);
        Integer code = IMessageType.HEART_BEAT_PONG.getCode();
        String message = "心跳成功";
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
        routeHeartbeatBatcher.refresh(state == null ? null : state.routeKeys());
        log.debug("心跳成功: event=connect.heartbeat action=pong status=success userId={} deviceGroup={} deviceType={} code={}",
                userId, deviceType.getGroup(), deviceType.getType(), code);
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
                log.debug("心跳 token 过期时间解析失败: event=connect.heartbeat action=parse-token-expire status=degraded reason={}",
                        e.getMessage());
                expiresAt = 0L;
            }
        }
        return expiresAt <= 0L || expiresAt - now <= thresholdMillis;
    }

    /**
     * 返回 token 对应且已验签通过的 userId；无效/过期返回 null。
     *
     * <p>同一 token 在 {@link #TOKEN_REVALIDATE_INTERVAL_MS} 复验窗口内、且未过期时，跳过全量验签与 JWT 解析，
     * 直接复用缓存 userId——{@code validateAccessToken} 无状态(签名+过期+类型)，签名对固定 token 恒定不变，
     * 过期由本方法用缓存的过期时间每心跳单独校验，故此路径<b>零安全降级</b>。token 变化、窗口到期或已过期时，
     * 走全量验签并刷新可信缓存。绝大多数心跳因此只做一次廉价指纹计算，避免 33k/s 级别的 HMAC 验签。</p>
     */
    String trustedUserIdOrValidate(ConnectionHeartbeatState state, String token, long now) {
        if (state != null) {
            long fingerprint = fingerprint(token);
            if (fingerprint == state.trustedTokenFingerprint()
                    && now - state.lastFullValidationAtMillis() < TOKEN_REVALIDATE_INTERVAL_MS
                    && state.tokenExpiresAtMillis() > now) {
                return state.trustedTokenUserId();
            }
            if (!JwtUtil.validateAccessToken(token)) {
                return null;
            }
            String tokenUserId = JwtUtil.getUsername(token);
            if (StringUtils.hasText(tokenUserId)) {
                state.markTokenTrusted(fingerprint, tokenUserId, now, expiresAtOf(token));
            }
            return tokenUserId;
        }
        // state 理论上握手后即挂载；缺失时退化为原始每心跳全量验签，保证安全。
        return JwtUtil.validateAccessToken(token) ? JwtUtil.getUsername(token) : null;
    }

    private static long expiresAtOf(String token) {
        try {
            java.util.Date exp = JwtUtil.getExpiresAt(token);
            return exp == null ? 0L : exp.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    /** 64-bit FNV-1a：廉价、分布良好，仅用于识别 token 是否变化（非安全哈希）。 */
    private static long fingerprint(String token) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0, n = token.length(); i < n; i++) {
            hash ^= token.charAt(i);
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
