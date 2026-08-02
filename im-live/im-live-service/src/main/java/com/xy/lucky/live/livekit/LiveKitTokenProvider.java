package com.xy.lucky.live.livekit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@Component
public class LiveKitTokenProvider {

    private static final Pattern ROOM_PATTERN = Pattern.compile("[A-Za-z0-9._:-]{1,128}");
    private static final Pattern IDENTITY_PATTERN = Pattern.compile("[A-Za-z0-9._:@-]{1,64}");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${lucky.im.live.livekit.server-url:ws://localhost:7880}")
    private String serverUrl;

    @Value("${lucky.im.live.livekit.api-key:}")
    private String apiKey;

    @Value("${lucky.im.live.livekit.api-secret:}")
    private String apiSecret;

    @Value("${lucky.im.live.livekit.token-ttl-seconds:7200}")
    private Long tokenTtlSeconds;

    @Value("${lucky.im.live.livekit.room-prefix:im-call}")
    private String roomPrefix;

    public LiveKitAccessToken issue(String roomId, String userId, String displayName) {
        String identity = normalizeIdentity(userId);
        String roomName = normalizeRoom(roomId);
        long now = Instant.now().getEpochSecond();
        long expiresAt = now + Math.max(60L, tokenTtlSeconds == null ? 7200L : tokenTtlSeconds);

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", requireConfigured(apiKey, "LiveKit api-key"));
        claims.put("sub", identity);
        claims.put("nbf", now);
        claims.put("exp", expiresAt);
        if (displayName != null && !displayName.isBlank()) {
            claims.put("name", displayName.trim());
        }

        Map<String, Object> videoGrant = new LinkedHashMap<>();
        videoGrant.put("roomJoin", true);
        videoGrant.put("room", roomName);
        videoGrant.put("canPublish", true);
        videoGrant.put("canSubscribe", true);
        videoGrant.put("canPublishData", true);
        claims.put("video", videoGrant);

        return new LiveKitAccessToken(
                fallback(serverUrl, "ws://localhost:7880"),
                roomName,
                identity,
                sign(claims),
                expiresAt
        );
    }

    private String normalizeIdentity(String userId) {
        String identity = userId == null ? "" : userId.trim();
        if (!IDENTITY_PATTERN.matcher(identity).matches()) {
            throw new IllegalArgumentException("invalid livekit identity");
        }
        return identity;
    }

    private String normalizeRoom(String roomId) {
        String room = roomId == null ? "" : roomId.trim();
        if (room.isBlank()) {
            throw new IllegalArgumentException("roomId is required");
        }
        room = fallback(roomPrefix, "im-call") + "-" + room.replaceAll("[^A-Za-z0-9._:-]", "-");
        if (room.length() > 128) {
            room = fallback(roomPrefix, "im-call") + "-" + shortHash(room);
        }
        if (!ROOM_PATTERN.matcher(room).matches()) {
            throw new IllegalArgumentException("invalid livekit room");
        }
        return room;
    }

    private String sign(Map<String, Object> claims) {
        try {
            String header = encodeJson(Map.of("alg", "HS256", "typ", "JWT"));
            String payload = encodeJson(claims);
            String content = header + "." + payload;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(requireConfigured(apiSecret, "LiveKit api-secret").getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return content + "." + base64Url(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            log.error("LiveKit token 签发失败: event=live.livekit action=sign-token status=failed reason={}",
                    e.getMessage(), e);
            throw new IllegalStateException("livekit token sign failed", e);
        }
    }

    private String encodeJson(Object value) throws JsonProcessingException {
        return base64Url(objectMapper.writeValueAsBytes(value));
    }

    private String shortHash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return base64Url(digest).substring(0, 22);
        } catch (Exception e) {
            throw new IllegalStateException("room hash failed", e);
        }
    }

    private String base64Url(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private String fallback(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private String requireConfigured(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " 未配置");
        }
        return value.trim();
    }
}
