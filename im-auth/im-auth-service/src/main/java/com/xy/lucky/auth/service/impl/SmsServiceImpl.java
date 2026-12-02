package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.auth.risk.AuthRiskGuard;
import com.xy.lucky.auth.service.RateLimitService;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.auth.sms.SmsDeliveryException;
import com.xy.lucky.auth.sms.SmsDeliveryGateway;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 短信验证码：码生成 / HMAC 存储 / Lua 原子消费 / 五维限流 / 风控闸门留在 im-auth（安全关注点）,
 * <b>短信投递委托 im-push 统一通知中心</b>（{@link SmsDeliveryGateway}）——im-auth 不再持有短信服务商凭证。
 *
 * <p>{@code sendMessage} 是<b>受理</b>语义：限流/风控通过 → 先存 HMAC 码 → 通知中心持久化受理（入 outbox）即返回,
 * 服务商调用与重试由 im-push 后台完成,供应商 RT 抖动不进登录入口。「先存码后受理」保证用户收到短信时码一定可校验；
 * 通知中心未受理则删码并向上抛出——绝不把「没准备好发送」伪装成「已受理」,用户重发窗口一到即可重新受理。
 *
 * <p>{@link RefreshScope}：短信配置可由 Nacos 热更新。
 */
@Slf4j
@Service
@RefreshScope
@RequiredArgsConstructor
public class SmsServiceImpl implements SmsService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final String FIELD_HASH = "h";
    private static final String FIELD_DEVICE = "d";
    private static final String FIELD_IP = "ip";
    private static final String FIELD_RETRY = "rc";

    private static final DefaultRedisScript<Long> VERIFY_AND_CONSUME_SCRIPT = new DefaultRedisScript<>(
            """
                    local key = KEYS[1]
                    local expectHash = ARGV[1]
                    local deviceId = ARGV[2]
                    local clientIp = ARGV[3]
                    local maxRetry = tonumber(ARGV[4])
                    
                    if redis.call('EXISTS', key) == 0 then return 0 end
                    
                    local retry = tonumber(redis.call('HGET', key, 'rc') or '0')
                    if retry >= maxRetry then
                      redis.call('DEL', key)
                      return -4
                    end
                    
                    local storedHash = redis.call('HGET', key, 'h')
                    if storedHash ~= expectHash then
                      retry = redis.call('HINCRBY', key, 'rc', 1)
                      if retry >= maxRetry then
                        redis.call('DEL', key)
                        return -4
                      end
                      return -1
                    end
                    
                    local storedDevice = redis.call('HGET', key, 'd') or ''
                    if storedDevice ~= '' and deviceId ~= '' and storedDevice ~= deviceId then
                      return -2
                    end
                    
                    local storedIp = redis.call('HGET', key, 'ip') or ''
                    if storedIp ~= '' and clientIp ~= '' and storedIp ~= clientIp then
                      return -3
                    end
                    
                    redis.call('DEL', key)
                    return 1
                    """,
            Long.class
    );

    private final RateLimitService rateLimitService;
    private final AuthRiskGuard authRiskGuard;
    private final StringRedisTemplate stringRedisTemplate;
    private final CryptoProperties cryptoProperties;
    private final SmsCodeProperties smsCodeProperties;
    private final SmsDeliveryGateway smsDeliveryGateway;

    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    private static String hmacSha256(String secret, String message) {
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("HMAC 密钥不能为空");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Hex.encodeHexString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }

    @Override
    public String generateAndStore(String phone, String clientIp, String deviceId) {
        if (!StringUtils.hasText(phone)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VALIDATION_INCOMPLETE);
        }

        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String codeHash = hmacSha256(cryptoProperties.getSign().getSecret(), code + ":" + phone);

        Map<String, String> record = Map.of(
                FIELD_HASH, codeHash,
                FIELD_DEVICE, StringUtils.hasText(deviceId) ? deviceId.trim() : "",
                FIELD_IP, StringUtils.hasText(clientIp) ? clientIp.trim() : "",
                FIELD_RETRY, "0"
        );

        String key = buildKey(phone);
        Duration ttl = smsCodeProperties.getTtl();
        stringRedisTemplate.opsForHash().putAll(key, record);
        if (!ttl.isZero() && !ttl.isNegative()) {
            stringRedisTemplate.expire(key, ttl);
        }
        return code;
    }

    @Override
    public VerifyResult verifyAndConsume(String phone, String plainCode, String deviceId, String clientIp) {
        if (!StringUtils.hasText(phone) || !StringUtils.hasText(plainCode)) {
            return VerifyResult.NOT_FOUND;
        }

        String expectedHash = hmacSha256(cryptoProperties.getSign().getSecret(), plainCode + ":" + phone);
        Long result = stringRedisTemplate.execute(
                VERIFY_AND_CONSUME_SCRIPT,
                List.of(buildKey(phone)),
                expectedHash,
                StringUtils.hasText(deviceId) ? deviceId.trim() : "",
                StringUtils.hasText(clientIp) ? clientIp.trim() : "",
                String.valueOf(smsCodeProperties.getMaxRetry())
        );

        VerifyResult verifyResult = switch (Objects.requireNonNullElse(result, 0L).intValue()) {
            case 1 -> VerifyResult.OK;
            case -1 -> VerifyResult.WRONG_CODE;
            case -2 -> VerifyResult.DEVICE_MISMATCH;
            case -3 -> VerifyResult.IP_MISMATCH;
            case -4 -> VerifyResult.LOCKED;
            default -> VerifyResult.NOT_FOUND;
        };
        if (meterRegistry != null) {
            Counter.builder("auth.sms.verify")
                    .description("SMS code verification outcomes")
                    .tag("result", verifyResult.name().toLowerCase())
                    .register(meterRegistry)
                    .increment();
        }
        return verifyResult;
    }

    @Override
    public void deleteCode(String phone) {
        if (StringUtils.hasText(phone)) {
            stringRedisTemplate.delete(buildKey(phone));
        }
    }

    /**
     * 受理发送请求：限流 → 风控 → 生成并存码 → 通知中心受理。
     *
     * @return true 表示已受理（短信将由 im-push 异步送达）；未受理抛异常,上游转「发送失败」
     */
    @Override
    public Boolean sendMessage(String phone, String clientIp, String deviceId) {
        rateLimitService.allowSmsSend(phone, clientIp, deviceId);
        authRiskGuard.checkSms(phone, deviceId, clientIp);
        String code = generateAndStore(phone, clientIp, deviceId);
        try {
            String requestId = smsDeliveryGateway.deliverCode(phone, code, smsCodeProperties.getTtl(), deviceId, clientIp);
            log.info("短信发送已受理: event=auth.sms action=accept status=queued requestId={} phone={}",
                    requestId, maskPhone(phone));
            return true;
        } catch (SmsDeliveryException e) {
            // 删码防「码存在但永远不会到达」,用户重发窗口一到即可重新受理
            deleteCode(phone);
            log.warn("短信发送未受理: event=auth.sms action=accept status=failed phone={} reason={}",
                    maskPhone(phone), e.getMessage());
            throw new AuthenticationFailException(ResultCode.AUTH_SMS_ERROR);
        }
    }

    /** 手机号脱敏（日志用）：前 3 后 4 保留。 */
    static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private String buildKey(String phone) {
        return IMConstant.SMS_KEY_PREFIX + DigestUtils.sha256Hex(phone);
    }
}
