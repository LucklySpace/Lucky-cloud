package com.xy.lucky.auth.service.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.xy.lucky.auth.config.LoginSecurityProperties;
import com.xy.lucky.auth.repository.AuthAccountRepository;
import com.xy.lucky.auth.service.LoginSecurityService;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

/**
 * 登录安全实现：Redis 用户登录画像 + 短信二次验证挑战。
 *
 * <p><b>存储设计</b>（全部 String 承载，经 {@link StringRedisTemplate} + 本类私有 ObjectMapper 读写，
 * 与 im-connect 的 DefaultTyping 注册表、RedisCache 的对象序列化互不纠缠——跨序列化器读写是本仓已
 * 踩过的坑，安全画像键空间从设计上隔离）：
 * <ul>
 *   <li>{@code im:auth:login:device:{userId}}  Hash：field=设备键（指纹优先），value=JSON 设备记录</li>
 *   <li>{@code im:auth:login:region:{userId}}  Hash：field=省级区划 ID，value=最近出现时间戳</li>
 *   <li>{@code im:auth:login:ticket:{ticket}}  String：JSON 挑战载荷，TTL 内一次性</li>
 * </ul>
 *
 * <p><b>判定顺序</b>：画像为空（首次登录）→ 建档放行；设备已知 → 仅查异地；设备未知 → 换设备挑战。
 * 任何解析失败（内网 IP 无归属、Redis 异常）都<b>fail-open 放行并告警</b>——登录安全是增强项，
 * 不能把可用性押在旁路数据上；真正的准入仍由密码/验证码认证保证。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginSecurityServiceImpl implements LoginSecurityService {

    private static final String DEVICE_KEY_PREFIX = "im:auth:login:device:";
    private static final String REGION_KEY_PREFIX = "im:auth:login:region:";
    private static final String TICKET_KEY_PREFIX = "im:auth:login:ticket:";

    private final LoginSecurityProperties properties;
    private final StringRedisTemplate stringRedisTemplate;
    private final AuthAccountRepository authAccountRepository;
    private final SmsService smsService;
    private final TaskExecutor taskExecutor;

    /** 私有 mapper：画像/票据 JSON 与全局配置解耦，字段演进容忍未知属性。 */
    private final ObjectMapper mapper = JsonMapper.builder()
            .changeDefaultPropertyInclusion(ignored -> JsonInclude.Value.construct(
                    JsonInclude.Include.NON_NULL, JsonInclude.Include.NON_NULL))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** 已知设备记录（Hash value）。字段演进只增不改语义。 */
    record DeviceRecord(String name, String type, String ip, Integer regionId, long lastSeenAt) {
    }

    /** 挑战票据载荷。含 mobile 明文仅存服务端 Redis，短 TTL，绝不出网。 */
    record TicketPayload(String userId, String deviceKey, String deviceName, String deviceType,
                         String clientIp, Integer regionId, String mobile, String reason) {
    }

    @Override
    public Assessment assess(LoginContext ctx) {
        if (!properties.isEnabled() || !StringUtils.hasText(ctx.deviceKey())) {
            return Assessment.PASS;
        }
        try {
            Map<Object, Object> knownDevices = stringRedisTemplate.opsForHash().entries(deviceKey(ctx.userId()));
            if (knownDevices.isEmpty()) {
                // 首次登录：建档放行。此时无任何基线可比对，拦截只会误伤全部新用户。
                recordLogin(ctx);
                return Assessment.PASS;
            }
            if (knownDevices.containsKey(ctx.deviceKey())) {
                if (isNewRegion(ctx)) {
                    return challenge(ctx, Reason.NEW_REGION);
                }
                recordLogin(ctx);
                return Assessment.PASS;
            }
            if (properties.isVerifyNewDevice()) {
                return challenge(ctx, Reason.NEW_DEVICE);
            }
            recordLogin(ctx);
            return Assessment.PASS;
        } catch (AuthenticationFailException e) {
            throw e;
        } catch (Exception e) {
            log.warn("登录安全评估异常，放行降级: userId={}", ctx.userId(), e);
            return Assessment.PASS;
        }
    }

    /** 异地判定：IP 省级归属可解析、开关开启、画像已有常用地、且当前省份从未出现。 */
    private boolean isNewRegion(LoginContext ctx) {
        if (!properties.isVerifyNewRegion() || ctx.regionId() == null) {
            return false;
        }
        Map<Object, Object> regions = stringRedisTemplate.opsForHash().entries(regionKey(ctx.userId()));
        return !regions.isEmpty() && !regions.containsKey(String.valueOf(ctx.regionId()));
    }

    /**
     * 生成挑战。未绑手机号时：{@link Reason#NEW_DEVICE}/{@link Reason#NEW_REGION} 属画像增强项，降级放行（记录 + 告警），
     * 不把用户锁在门外；{@link Reason#RISK_CONTROL} 是风控明确要求拦截，无法完成挑战即拒绝
     * （与 sms/scan 分支对风控挑战的处置一致：{@code AUTH_RATE_LIMITED}），否则风控挑战对未绑手机的账号形同虚设。
     */
    @Override
    public Assessment challenge(LoginContext ctx, Reason reason) {
        String mobile = resolveMobile(ctx.userId());
        if (!StringUtils.hasText(mobile)) {
            if (reason == Reason.RISK_CONTROL) {
                log.warn("风控挑战但账号未绑定手机号，拒绝登录: event=auth.login action=challenge status=rejected reason={} userId={} ip={}",
                        reason, ctx.userId(), ctx.clientIp());
                throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
            }
            log.warn("触发{}验证但账号未绑定手机号，降级放行: userId={}, ip={}", reason, ctx.userId(), ctx.clientIp());
            recordLogin(ctx);
            return Assessment.PASS;
        }
        String ticket = UUID.randomUUID().toString().replace("-", "");
        TicketPayload payload = new TicketPayload(ctx.userId(), ctx.deviceKey(), ctx.deviceName(),
                ctx.deviceType(), ctx.clientIp(), ctx.regionId(), mobile, reason.name());
        stringRedisTemplate.opsForValue().set(TICKET_KEY_PREFIX + ticket, toJson(payload),
                Duration.ofSeconds(Math.max(60, properties.getTicketTtlSeconds())));
        log.info("登录二次验证挑战: userId={}, reason={}, ip={}, region={}",
                ctx.userId(), reason, ctx.clientIp(), ctx.regionId());
        return new Assessment(reason, ticket, maskMobile(mobile));
    }

    @Override
    public boolean sendVerifySms(String ticket) {
        TicketPayload payload = loadTicket(ticket);
        return Boolean.TRUE.equals(
                smsService.sendMessage(payload.mobile(), payload.clientIp(), payload.deviceKey()));
    }

    @Override
    public LoginContext verifyAndConsume(String ticket, String code) {
        if (!StringUtils.hasText(code)) {
            throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
        TicketPayload payload = loadTicket(ticket);
        SmsService.VerifyResult result = smsService.verifyAndConsume(
                payload.mobile(), code, payload.deviceKey(), payload.clientIp());
        switch (result) {
            case OK -> {
                stringRedisTemplate.delete(TICKET_KEY_PREFIX + ticket);
                LoginContext ctx = new LoginContext(payload.userId(), payload.deviceKey(), payload.deviceName(),
                        payload.deviceType(), payload.clientIp(), payload.regionId());
                recordLogin(ctx);
                log.info("登录二次验证通过: userId={}, reason={}", payload.userId(), payload.reason());
                return ctx;
            }
            case LOCKED -> throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_LOCKED);
            default -> throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
    }

    @Override
    public void recordLogin(LoginContext ctx) {
        if (!properties.isEnabled() || !StringUtils.hasText(ctx.deviceKey())) {
            return;
        }
        // 画像写入移出登录主链路：Redis 抖动不拖慢登录，失败只损失一次画像更新（下次登录补上）
        taskExecutor.execute(() -> {
            try {
                doRecord(ctx);
            } catch (Exception e) {
                log.warn("登录画像记录失败: userId={}", ctx.userId(), e);
            }
        });
    }

    private void doRecord(LoginContext ctx) {
        long now = System.currentTimeMillis();
        String devKey = deviceKey(ctx.userId());
        DeviceRecord record = new DeviceRecord(ctx.deviceName(), ctx.deviceType(), ctx.clientIp(),
                ctx.regionId(), now);
        stringRedisTemplate.opsForHash().put(devKey, ctx.deviceKey(), toJson(record));
        evictOldestDevices(devKey);
        if (ctx.regionId() != null) {
            stringRedisTemplate.opsForHash().put(regionKey(ctx.userId()),
                    String.valueOf(ctx.regionId()), String.valueOf(now));
        }
        Duration ttl = Duration.ofDays(Math.max(1, properties.getProfileTtlDays()));
        stringRedisTemplate.expire(devKey, ttl);
        stringRedisTemplate.expire(regionKey(ctx.userId()), ttl);
    }

    /** 超上限按 lastSeenAt 淘汰最久未用设备，防画像无限膨胀（丢失即回归「新设备」语义，安全侧无损）。 */
    private void evictOldestDevices(String devKey) {
        Map<Object, Object> all = stringRedisTemplate.opsForHash().entries(devKey);
        int max = Math.max(1, properties.getMaxKnownDevices());
        if (all.size() <= max) {
            return;
        }
        all.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> lastSeenOf((String) e.getValue())))
                .limit(all.size() - max)
                .forEach(e -> stringRedisTemplate.opsForHash().delete(devKey, e.getKey()));
    }

    private long lastSeenOf(String json) {
        try {
            DeviceRecord r = mapper.readValue(json, DeviceRecord.class);
            return r.lastSeenAt();
        } catch (Exception e) {
            return 0L; // 解析失败视为最旧，优先淘汰
        }
    }

    private TicketPayload loadTicket(String ticket) {
        if (!StringUtils.hasText(ticket)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VERIFY_TICKET_INVALID);
        }
        String json = stringRedisTemplate.opsForValue().get(TICKET_KEY_PREFIX + ticket);
        if (!StringUtils.hasText(json)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VERIFY_TICKET_INVALID);
        }
        try {
            return mapper.readValue(json, TicketPayload.class);
        } catch (Exception e) {
            throw new AuthenticationFailException(ResultCode.AUTH_VERIFY_TICKET_INVALID, e);
        }
    }

    private String resolveMobile(String userId) {
        try {
            ImUserPo account = authAccountRepository.findAccountById(Long.valueOf(userId));
            return account == null ? null : account.getMobile();
        } catch (Exception e) {
            log.warn("查询账号手机号失败: userId={}", userId, e);
            return null;
        }
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("登录画像序列化失败", e);
        }
    }

    static String maskMobile(String mobile) {
        if (!StringUtils.hasText(mobile) || mobile.length() < 7) {
            return "****";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    private static String deviceKey(String userId) {
        return DEVICE_KEY_PREFIX + userId;
    }

    private static String regionKey(String userId) {
        return REGION_KEY_PREFIX + userId;
    }
}
