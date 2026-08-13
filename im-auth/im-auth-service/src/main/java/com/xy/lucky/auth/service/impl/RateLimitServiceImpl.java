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
 * 接口频率限制（短信多维度限流 + 通用双计数器窗口）
 *
 * <p><b>短信限流五个维度一段 Lua 原子完成</b>（拼「先 GET 再 SET」在高并发下会出现
 * TTL 丢失、窗口重复初始化、计数不准）：
 * <ol>
 *   <li>封禁标记检查（命中即拒）；</li>
 *   <li>同号重发最小间隔（SET NX,典型 60s——前端倒计时之外的服务端护栏）；</li>
 *   <li>手机号窗口计数（分钟级防连发）；</li>
 *   <li>手机号日窗口计数（短信成本护栏）；</li>
 *   <li>IP / 设备窗口计数（拦脚本洪峰与多号轰炸,标识缺失时该维度自动停用,
 *       避免把所有无标识请求算进同一个计数器形成误全局限流）。</li>
 * </ol>
 * 超限只封禁<b>越限的那个维度</b>：手机号超发不连坐同 IP 的其他用户（CGNAT 场景一个
 * 出口 IP 背后可能是成千上万真实用户）。
 *
 * <p>Redis Key 规范（敏感标识一律 SHA-256 摘要）：
 * <ul>
 *   <li>{@code im:auth:rate_limit:sms:phone:{hash}}     - 手机号窗口计数</li>
 *   <li>{@code im:auth:rate_limit:sms:phone:day:{hash}} - 手机号日计数</li>
 *   <li>{@code im:auth:rate_limit:sms:resend:{hash}}    - 同号重发间隔标记</li>
 *   <li>{@code im:auth:rate_limit:sms:ip:{ip}}          - IP 计数（IP 本身不敏感）</li>
 *   <li>{@code im:auth:rate_limit:sms:device:{hash}}    - 设备 ID 计数</li>
 *   <li>{@code im:auth:block:sms:{phone|ip|device}:{…}} - 各维度封禁标记</li>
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

    /**
     * 短信发送准入（原子）。返回码：0=放行,1=已封禁,2=重发过快,
     * 3=手机号窗口超限,4=手机号日限超限,5=IP 超限,6=设备超限。
     *
     * <p>KEYS: 1-3 封禁标记(phone/ip/device) 4 重发标记 5 手机号窗口 6 手机号日窗口 7 IP 窗口 8 设备窗口 9 全局日窗口
     * <p>ARGV: 1 重发间隔秒(0=停用) 2 窗口秒 3 手机号窗口上限 4 日窗口秒 5 日上限(0=停用)
     *          6 IP 上限(0=停用) 7 设备上限(0=停用) 8 封禁秒(0=不封禁) 9 全局日上限(0=停用)
     *
     * <p>全局日预算在最前（封禁之后）检查：这是成本止血阀，一旦触顶所有请求即拒，
     * 且<b>只读不增</b>——真正的计数留到该请求通过所有维度、确定要发送时（末尾）再 INCR，
     * 避免被拒请求虚增全局预算把闸门误关。
     *
     * <p>重发标记在窗口检查之前占位：被后续维度拒绝的请求同样消耗一次间隔——
     * 这些请求本就处于超限状态,让其冷却而非立刻重试是期望行为。
     */
    private static final DefaultRedisScript<Long> SMS_ALLOW_SCRIPT = new DefaultRedisScript<>(
            """
                    if redis.call('EXISTS', KEYS[1]) == 1 then return 1 end
                    if tonumber(ARGV[6]) > 0 and redis.call('EXISTS', KEYS[2]) == 1 then return 1 end
                    if tonumber(ARGV[7]) > 0 and redis.call('EXISTS', KEYS[3]) == 1 then return 1 end

                    local globalLimit = tonumber(ARGV[9])
                    if globalLimit > 0 then
                      local g = tonumber(redis.call('GET', KEYS[9]) or '0')
                      if g >= globalLimit then return 7 end
                    end

                    if tonumber(ARGV[1]) > 0 then
                      if not redis.call('SET', KEYS[4], '1', 'NX', 'EX', tonumber(ARGV[1])) then
                        return 2
                      end
                    end

                    local blockTtl = tonumber(ARGV[8])

                    local pm = redis.call('INCR', KEYS[5])
                    if pm == 1 then redis.call('EXPIRE', KEYS[5], tonumber(ARGV[2])) end
                    if pm > tonumber(ARGV[3]) then
                      if blockTtl > 0 then redis.call('SET', KEYS[1], '1', 'EX', blockTtl) end
                      return 3
                    end

                    if tonumber(ARGV[5]) > 0 then
                      local pd = redis.call('INCR', KEYS[6])
                      if pd == 1 then redis.call('EXPIRE', KEYS[6], tonumber(ARGV[4])) end
                      if pd > tonumber(ARGV[5]) then
                        if blockTtl > 0 then redis.call('SET', KEYS[1], '1', 'EX', blockTtl) end
                        return 4
                      end
                    end

                    if tonumber(ARGV[6]) > 0 then
                      local ic = redis.call('INCR', KEYS[7])
                      if ic == 1 then redis.call('EXPIRE', KEYS[7], tonumber(ARGV[2])) end
                      if ic > tonumber(ARGV[6]) then
                        if blockTtl > 0 then redis.call('SET', KEYS[2], '1', 'EX', blockTtl) end
                        return 5
                      end
                    end

                    if tonumber(ARGV[7]) > 0 then
                      local dc = redis.call('INCR', KEYS[8])
                      if dc == 1 then redis.call('EXPIRE', KEYS[8], tonumber(ARGV[2])) end
                      if dc > tonumber(ARGV[7]) then
                        if blockTtl > 0 then redis.call('SET', KEYS[3], '1', 'EX', blockTtl) end
                        return 6
                      end
                    end

                    -- 通过所有维度、确定放行：此刻才把全局日预算计数 +1（被拒请求不计入）
                    if globalLimit > 0 then
                      local gc = redis.call('INCR', KEYS[9])
                      if gc == 1 then redis.call('EXPIRE', KEYS[9], tonumber(ARGV[4])) end
                    end

                    return 0
                    """,
            Long.class
    );

    private static final String RATE_PHONE_PREFIX = "im:auth:rate_limit:sms:phone:";
    private static final String RATE_PHONE_DAY_PREFIX = "im:auth:rate_limit:sms:phone:day:";
    private static final String RATE_GLOBAL_DAY_KEY = "im:auth:rate_limit:sms:global:day";
    private static final String RATE_RESEND_PREFIX = "im:auth:rate_limit:sms:resend:";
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
            throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
        }
        long countA = ((Number) counts.get(0)).longValue();
        long countB = ((Number) counts.get(1)).longValue();
        if (countA > maxAttempts || countB > maxAttempts) {
            throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
        }
    }

    /**
     * 校验短信发送频率（单次 Lua 原子完成检查、计数与封禁）。
     *
     * @return true 表示允许发送
     * @throws AuthenticationFailException 已封禁或超出任一维度限制时抛出
     */
    @Override
    public boolean allowSmsSend(String phone, String clientIp, String deviceId) {
        SmsCodeProperties.RateLimit cfg = smsCodeProperties.getRateLimit();

        String phoneHash = DigestUtils.sha256Hex(Objects.requireNonNullElse(phone, ""));
        boolean hasIp = StringUtils.hasText(clientIp);
        boolean hasDevice = StringUtils.hasText(deviceId);
        // 标识缺失的维度停用(上限传 0):否则所有无标识请求共享同一计数器,变成误全局限流
        String deviceHash = hasDevice ? DigestUtils.sha256Hex(deviceId.trim()) : "-";
        String ip = hasIp ? clientIp.trim() : "-";

        Long result = stringRedisTemplate.execute(
                SMS_ALLOW_SCRIPT,
                List.of(
                        BLOCK_PHONE_PREFIX + phoneHash,
                        BLOCK_IP_PREFIX + ip,
                        BLOCK_DEVICE_PREFIX + deviceHash,
                        RATE_RESEND_PREFIX + phoneHash,
                        RATE_PHONE_PREFIX + phoneHash,
                        RATE_PHONE_DAY_PREFIX + phoneHash,
                        RATE_IP_PREFIX + ip,
                        RATE_DEVICE_PREFIX + deviceHash,
                        RATE_GLOBAL_DAY_KEY),
                String.valueOf(seconds(cfg.getResendInterval())),
                String.valueOf(Math.max(1L, seconds(cfg.getWindow()))),
                String.valueOf(cfg.getPhoneLimit()),
                String.valueOf(Duration.ofDays(1).toSeconds()),
                String.valueOf(cfg.getPhoneDailyLimit()),
                String.valueOf(hasIp ? cfg.getIpLimit() : 0),
                String.valueOf(hasDevice ? cfg.getDeviceLimit() : 0),
                String.valueOf(seconds(cfg.getBlockDuration())),
                String.valueOf(cfg.getGlobalDailyLimit()));

        int code = Objects.requireNonNullElse(result, 0L).intValue();
        if (code == 0) {
            return true;
        }
        // 全局预算触顶是成本事故信号，单独 error 级告警（其余维度 warn）
        if (code == 7) {
            log.error("短信全局日预算触顶，已暂停发送(事故止血): event=auth.sms action=rate-limit status=global-budget-exceeded limit={}",
                    cfg.getGlobalDailyLimit());
        } else {
            log.warn("短信发送被限流: event=auth.sms action=rate-limit status=rejected reason={} ipPresent={} devicePresent={}",
                    reasonOf(code), hasIp, hasDevice);
        }
        throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
    }

    private static long seconds(Duration duration) {
        return duration == null || duration.isNegative() ? 0L : duration.toSeconds();
    }

    private static String reasonOf(int code) {
        return switch (code) {
            case 1 -> "blocked";
            case 2 -> "resend_too_soon";
            case 3 -> "phone_window";
            case 4 -> "phone_daily";
            case 5 -> "ip_window";
            case 6 -> "device_window";
            case 7 -> "global_daily_budget";
            default -> "unknown_" + code;
        };
    }
}
