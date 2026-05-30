package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.auth.service.RateLimitService;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * 接口频率限制（短信多维度封禁 + 通用双计数器窗口）
 *
 * <p>短信：对手机号、IP、设备 ID 三个维度分别维护计数器，任一维度超出阈值则：
 * <ol>
 *   <li>将该维度对应的标识写入封禁 Key（TTL = 封禁时长）</li>
 *   <li>抛出 {@code TOO_MANY_REQUESTS} 异常阻断后续请求</li>
 * </ol>
 *
 * <p>Redis Key 规范（均以 SHA-256 摘要存储敏感信息以防信息泄露）：
 * <ul>
 *   <li>{@code im:auth:rate_limit:sms:phone:{hash}} - 手机号计数</li>
 *   <li>{@code im:auth:rate_limit:sms:ip:{ip}}      - IP 计数（IP 本身不敏感）</li>
 *   <li>{@code im:auth:rate_limit:sms:device:{hash}} - 设备 ID 计数</li>
 *   <li>{@code im:auth:block:sms:phone:{hash}}       - 手机号封禁标记</li>
 *   <li>{@code im:auth:block:sms:ip:{ip}}            - IP 封禁标记</li>
 *   <li>{@code im:auth:block:sms:device:{hash}}      - 设备 ID 封禁标记</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements RateLimitService {

    /**
     * 双 Key INCR + 首次 EXPIRE 在一次脚本中完成（登录/OAuth 等热路径单次 RTT）。
     */
    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> DUAL_KEY_WINDOW_INCR_SCRIPT = new DefaultRedisScript<>(
            """
                    local a = redis.call('INCR', KEYS[1])
                    if a == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end
                    local b = redis.call('INCR', KEYS[2])
                    if b == 1 then redis.call('EXPIRE', KEYS[2], tonumber(ARGV[1])) end
                    return {a, b}
                    """,
            List.class
    );

    private static final String RATE_PHONE_PREFIX = "im:auth:rate_limit:sms:phone:";
    private static final String RATE_IP_PREFIX = "im:auth:rate_limit:sms:ip:";
    private static final String RATE_DEVICE_PREFIX = "im:auth:rate_limit:sms:device:";
    private static final String BLOCK_PHONE_PREFIX = "im:auth:block:sms:phone:";
    private static final String BLOCK_IP_PREFIX = "im:auth:block:sms:ip:";
    private static final String BLOCK_DEVICE_PREFIX = "im:auth:block:sms:device:";

    private final StringRedisTemplate stringRedisTemplate;
    private final SmsCodeProperties smsCodeProperties;

    @Override
    public void enforceDualKeyFixedWindow(String keyA, String keyB, int maxAttempts, Duration window) {
        long ttlSec = window == null || window.isNegative() || window.isZero()
                ? 300L
                : Math.max(1L, window.toSeconds());
        @SuppressWarnings("unchecked")
        List<Object> counts = stringRedisTemplate.execute(
                DUAL_KEY_WINDOW_INCR_SCRIPT,
                List.of(keyA, keyB),
                Long.toString(ttlSec));
        if (counts == null || counts.size() < 2) {
            throw new AuthenticationFailException(ResultCode.TOO_MANY_REQUESTS);
        }
        long countA = ((Number) counts.get(0)).longValue();
        long countB = ((Number) counts.get(1)).longValue();
        if (countA > maxAttempts || countB > maxAttempts) {
            throw new AuthenticationFailException(ResultCode.TOO_MANY_REQUESTS);
        }
    }

    private long incrementWithWindow(String key, Duration window) {
        Long count = stringRedisTemplate.opsForValue().increment(key);
        long c = Objects.requireNonNullElse(count, 0L);
        if (c == 1L && window != null && !window.isZero() && !window.isNegative()) {
            stringRedisTemplate.expire(key, window);
        }
        return c;
    }

    /**
     * 校验短信发送频率，超出限制则封禁并抛出异常
     *
     * @param phone    手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return true 表示允许发送
     * @throws AuthenticationFailException 已封禁或超出频率时抛出
     */
    @Override
    public boolean allowSmsSend(String phone, String clientIp, String deviceId) {
        SmsCodeProperties.RateLimit cfg = smsCodeProperties.getRateLimit();

        if (isBlocked(phone, clientIp, deviceId)) {
            throw new AuthenticationFailException(ResultCode.TOO_MANY_REQUESTS);
        }

        String phoneKey = RATE_PHONE_PREFIX + DigestUtils.sha256Hex(Objects.requireNonNullElse(phone, ""));
        String ipKey = RATE_IP_PREFIX + Objects.requireNonNullElse(clientIp, "");
        String deviceKey = RATE_DEVICE_PREFIX + DigestUtils.sha256Hex(Objects.requireNonNullElse(deviceId, ""));

        boolean phoneOk = withinLimit(phoneKey, cfg.getPhoneLimit(), cfg.getWindow());
        boolean ipOk = withinLimit(ipKey, cfg.getIpLimit(), cfg.getWindow());
        boolean deviceOk = withinLimit(deviceKey, cfg.getDeviceLimit(), cfg.getWindow());

        if (phoneOk && ipOk && deviceOk) {
            return true;
        }

        applyBlock(phone, clientIp, deviceId, cfg.getBlockDuration());
        throw new AuthenticationFailException(ResultCode.TOO_MANY_REQUESTS);
    }

    /**
     * 检查是否已被封禁（任一维度有封禁标记即视为封禁）
     */
    private boolean isBlocked(String phone, String clientIp, String deviceId) {
        if (StringUtils.hasText(phone)
                && stringRedisTemplate.hasKey(BLOCK_PHONE_PREFIX + DigestUtils.sha256Hex(phone))) {
            return true;
        }
        if (StringUtils.hasText(clientIp)
                && stringRedisTemplate.hasKey(BLOCK_IP_PREFIX + clientIp)) {
            return true;
        }
        return StringUtils.hasText(deviceId)
                && stringRedisTemplate.hasKey(BLOCK_DEVICE_PREFIX + DigestUtils.sha256Hex(deviceId));
    }

    /**
     * 原子递增计数并判断是否在限制内
     *
     * <p>首次创建 Key 时设置窗口 TTL，保证计数器不会永久累积。
     *
     * @param key    Redis 计数 Key
     * @param limit  窗口内最大允许次数
     * @param window 统计窗口时长
     * @return true 表示未超出限制
     */
    private boolean withinLimit(String key, int limit, Duration window) {
        return incrementWithWindow(key, window) <= limit;
    }

    /**
     * 对超限的维度写入封禁标记
     *
     * @param phone    手机号（可能为 null）
     * @param clientIp 客户端 IP（可能为 null）
     * @param deviceId 设备 ID（可能为 null）
     * @param duration 封禁时长
     */
    private void applyBlock(String phone, String clientIp, String deviceId, Duration duration) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return;
        }
        if (StringUtils.hasText(phone)) {
            stringRedisTemplate.opsForValue().set(BLOCK_PHONE_PREFIX + DigestUtils.sha256Hex(phone), "1", duration);
        }
        if (StringUtils.hasText(clientIp)) {
            stringRedisTemplate.opsForValue().set(BLOCK_IP_PREFIX + clientIp, "1", duration);
        }
        if (StringUtils.hasText(deviceId)) {
            stringRedisTemplate.opsForValue().set(BLOCK_DEVICE_PREFIX + DigestUtils.sha256Hex(deviceId), "1", duration);
        }
    }
}
