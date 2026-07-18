package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;
import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.auth.service.SliderCaptchaService;
import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Redis backed slider challenge service.
 *
 * <p>challenge 为短 TTL、一次性消费，并绑定手机号/IP/设备，避免短信接口被直接重放调用。
 */
@Service
@RefreshScope
@RequiredArgsConstructor
public class SliderCaptchaServiceImpl implements SliderCaptchaService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String KEY_PREFIX = "im:auth:slider_captcha:";
    private static final String FIELD_PHONE = "p";
    private static final String FIELD_IP = "ip";
    private static final String FIELD_DEVICE = "d";
    private static final String FIELD_TOKEN = "t";
    private static final Pattern TRACK_POINT_SEPARATOR = Pattern.compile(";");
    private static final Pattern TRACK_VALUE_SEPARATOR = Pattern.compile(",");

    private static final DefaultRedisScript<Long> VERIFY_AND_CONSUME_SCRIPT = new DefaultRedisScript<>(
            """
                    local key = KEYS[1]
                    local phoneHash = ARGV[1]
                    local clientIp = ARGV[2]
                    local deviceHash = ARGV[3]
                    local tokenHash = ARGV[4]
                    
                    if redis.call('EXISTS', key) == 0 then return 0 end
                    if redis.call('HGET', key, 'p') ~= phoneHash then return -1 end
                    if redis.call('HGET', key, 'ip') ~= clientIp then return -2 end
                    if redis.call('HGET', key, 'd') ~= deviceHash then return -3 end
                    if redis.call('HGET', key, 't') ~= tokenHash then return -4 end
                    
                    redis.call('DEL', key)
                    return 1
                    """,
            Long.class
    );

    private final StringRedisTemplate stringRedisTemplate;
    private final CryptoProperties cryptoProperties;
    private final SmsCodeProperties smsCodeProperties;

    @Override
    public SliderCaptchaChallengeVo issue(String phone, String clientIp, String deviceId) {
        if (!smsCodeProperties.getSliderCaptcha().isEnabled()) {
            return SliderCaptchaChallengeVo.builder()
                    .challengeId("disabled")
                    .token("disabled")
                    .expireAt(System.currentTimeMillis())
                    .build();
        }
        if (!StringUtils.hasText(phone)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VALIDATION_INCOMPLETE);
        }

        String challengeId = UUID.randomUUID().toString().replace("-", "");
        String nonce = randomHex(24);
        String token = hmacSha256(secret(), challengeId + ":" + normalize(phone) + ":" + normalize(clientIp) + ":" + normalize(deviceId) + ":" + nonce);
        Duration ttl = positiveTtl();
        long expireAt = System.currentTimeMillis() + ttl.toMillis();

        stringRedisTemplate.opsForHash().putAll(key(challengeId), Map.of(
                FIELD_PHONE, digest(normalize(phone)),
                FIELD_IP, normalize(clientIp),
                FIELD_DEVICE, digest(normalize(deviceId)),
                FIELD_TOKEN, digest(token)
        ));
        stringRedisTemplate.expire(key(challengeId), ttl);

        return SliderCaptchaChallengeVo.builder()
                .challengeId(challengeId)
                .token(token)
                .expireAt(expireAt)
                .build();
    }

    @Override
    public void verifyAndConsume(
            String challengeId,
            String token,
            String phone,
            String clientIp,
            String deviceId,
            long durationMs,
            int distance,
            String track,
            String signature) {
        if (!smsCodeProperties.getSliderCaptcha().isEnabled()) {
            return;
        }
        if (!StringUtils.hasText(challengeId)
                || !StringUtils.hasText(token)
                || !StringUtils.hasText(phone)
                || !StringUtils.hasText(track)
                || !StringUtils.hasText(signature)) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        validateBehavior(challengeId, token, phone, durationMs, distance, track, signature);

        Long result = stringRedisTemplate.execute(
                VERIFY_AND_CONSUME_SCRIPT,
                List.of(key(challengeId)),
                digest(normalize(phone)),
                normalize(clientIp),
                digest(normalize(deviceId)),
                digest(token)
        );

        if (Objects.requireNonNullElse(result, 0L) != 1L) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
    }

    private void validateBehavior(
            String challengeId,
            String token,
            String phone,
            long durationMs,
            int distance,
            String track,
            String signature) {
        SmsCodeProperties.SliderCaptcha cfg = smsCodeProperties.getSliderCaptcha();
        if (durationMs < cfg.getMinDurationMs() || durationMs > cfg.getMaxDurationMs()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        if (distance < cfg.getMinDistance() || distance > cfg.getMaxDistance()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        if (track.length() > cfg.getMaxTrackPayloadLength()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }

        TrackStats stats = parseTrack(track, cfg);
        if (Math.abs(stats.lastX() - distance) > cfg.getDistanceTolerance()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        if (Math.abs(stats.lastT() - durationMs) > 300) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }

        String payload = signaturePayload(challengeId, phone, distance, durationMs, track);
        String expectedSignature = hmacSha256(token, payload);
        if (!constantTimeEquals(expectedSignature, normalize(signature))) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
    }

    private TrackStats parseTrack(String track, SmsCodeProperties.SliderCaptcha cfg) {
        String[] points = TRACK_POINT_SEPARATOR.split(track);
        if (points.length < cfg.getMinTrackPoints()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }

        int lastX = Integer.MIN_VALUE;
        long lastT = -1;
        int backwards = 0;

        for (String point : points) {
            String[] values = TRACK_VALUE_SEPARATOR.split(point);
            if (values.length != 3) {
                throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
            }

            int x;
            long t;
            try {
                x = Integer.parseInt(values[0]);
                Integer.parseInt(values[1]);
                t = Long.parseLong(values[2]);
            } catch (NumberFormatException ex) {
                throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
            }

            if (x < 0 || x > cfg.getMaxDistance() || t < 0 || t > cfg.getMaxDurationMs() + 500) {
                throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
            }
            if (lastT > t) {
                throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
            }
            if (lastX != Integer.MIN_VALUE && x + cfg.getDistanceTolerance() < lastX) {
                backwards++;
            }

            lastX = x;
            lastT = t;
        }

        if (backwards > 1 || lastX == Integer.MIN_VALUE || lastT < cfg.getMinDurationMs()) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        return new TrackStats(lastX, lastT);
    }

    private String signaturePayload(String challengeId, String phone, int distance, long durationMs, String track) {
        return normalize(challengeId) + "|" + normalize(phone) + "|" + distance + "|" + durationMs + "|" + normalize(track);
    }

    private boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(
                normalize(left).getBytes(StandardCharsets.UTF_8),
                normalize(right).getBytes(StandardCharsets.UTF_8)
        );
    }

    private Duration positiveTtl() {
        Duration ttl = smsCodeProperties.getSliderCaptcha().getTtl();
        return ttl == null || ttl.isZero() || ttl.isNegative() ? Duration.ofMinutes(2) : ttl;
    }

    private String key(String challengeId) {
        return KEY_PREFIX + normalize(challengeId);
    }

    private String secret() {
        String secret = cryptoProperties.getSign().getSecret();
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("HMAC 密钥不能为空");
        }
        return secret;
    }

    private String randomHex(int bytes) {
        byte[] buffer = new byte[bytes];
        SECURE_RANDOM.nextBytes(buffer);
        return HexFormat.of().formatHex(buffer);
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : "";
    }

    private String digest(String value) {
        return DigestUtils.sha256Hex(normalize(value));
    }

    private String hmacSha256(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Hex.encodeHexString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }

    private record TrackStats(int lastX, long lastT) {
    }
}
