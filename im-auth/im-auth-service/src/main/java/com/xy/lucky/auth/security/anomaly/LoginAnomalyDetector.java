package com.xy.lucky.auth.security.anomaly;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 登录异常检测（ITDR 信号：从「登录成功做了什么」识别身份是否被滥用）。
 *
 * <p>四类检测，输出风险等级 + 命中异常，供审计落库与处置联动：
 * <ul>
 *   <li><b>NEW_DEVICE</b> / <b>NEW_REGION</b>：只读复用 {@code LoginSecurityService} 已维护的
 *       用户画像（设备键 Hash / 常用省份 Hash），画像空=首次登录不算异常。</li>
 *   <li><b>IMPOSSIBLE_TRAVEL</b>：本检测器自维护「上次成功登录省份+时间」，短时间跨省即命中
 *       （物理上不可能的行程）。</li>
 *   <li><b>PASSWORD_SPRAY</b>：失败登录按 IP 汇聚不同账号（{@link #recordFailure}），
 *       同 IP 短窗内失败账号数超阈值=喷洒特征，随后该 IP 的成功登录附加此信号。</li>
 * </ul>
 *
 * <p>定级：不可能行程 / 喷洒 / (新设备且新省份) → HIGH；单一新设备或新省份 → MEDIUM；否则 LOW。
 * 检测全程 fail-open：Redis 异常不阻断登录，仅记 warn 返回 LOW。
 *
 * <p>与 {@code LoginSecurityServiceImpl} 共享设备/省份画像键（只读，写由后者的 recordLogin 负责）；
 * 本类只写自有键 {@code im:auth:login:last:*} 与 {@code im:auth:login:spray:*}，键空间不冲突。
 */
@Slf4j
@Component
public class LoginAnomalyDetector {

    // 与 LoginSecurityServiceImpl 一致（只读）
    private static final String DEVICE_KEY_PREFIX = "im:auth:login:device:";
    private static final String REGION_KEY_PREFIX = "im:auth:login:region:";
    // 本检测器自有
    private static final String LAST_KEY_PREFIX = "im:auth:login:last:";
    private static final String SPRAY_KEY_PREFIX = "im:auth:login:spray:";

    /** 不可能行程时间阈值：跨省且间隔小于此值即命中。 */
    private static final Duration IMPOSSIBLE_TRAVEL_WINDOW = Duration.ofMinutes(30);
    /** 上次登录记录保留时长（超过则不再参与不可能行程判定）。 */
    private static final Duration LAST_LOGIN_TTL = Duration.ofDays(2);
    /** 密码喷洒：观察窗与「不同账号失败数」阈值。 */
    private static final Duration SPRAY_WINDOW = Duration.ofMinutes(10);
    private static final int SPRAY_DISTINCT_THRESHOLD = 5;

    public static final String NEW_DEVICE = "NEW_DEVICE";
    public static final String NEW_REGION = "NEW_REGION";
    public static final String IMPOSSIBLE_TRAVEL = "IMPOSSIBLE_TRAVEL";
    public static final String PASSWORD_SPRAY = "PASSWORD_SPRAY";

    public static final String RISK_LOW = "LOW";
    public static final String RISK_MEDIUM = "MEDIUM";
    public static final String RISK_HIGH = "HIGH";

    private final StringRedisTemplate redis;

    public LoginAnomalyDetector(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 检测结果。 */
    public record Result(String riskLevel, List<String> anomalies) {
        public String anomaliesCsv() {
            return anomalies.isEmpty() ? null : String.join(",", anomalies);
        }
        public boolean isHigh() {
            return RISK_HIGH.equals(riskLevel);
        }
    }

    /**
     * 成功登录时检测异常并（副作用）刷新「上次登录省份」。
     *
     * @param userId    已认证用户
     * @param deviceKey 设备身份键（指纹优先）
     * @param regionId  IP 省级区划（可空=内网/解析失败，跳过省份类判定）
     * @param clientIp  客户端 IP
     */
    public Result detectOnSuccess(String userId, String deviceKey, Integer regionId, String clientIp) {
        List<String> anomalies = new ArrayList<>();
        try {
            if (isNewDevice(userId, deviceKey)) {
                anomalies.add(NEW_DEVICE);
            }
            if (isNewRegion(userId, regionId)) {
                anomalies.add(NEW_REGION);
            }
            if (isImpossibleTravel(userId, regionId)) {
                anomalies.add(IMPOSSIBLE_TRAVEL);
            }
            if (isSprayingIp(clientIp)) {
                anomalies.add(PASSWORD_SPRAY);
            }
            rememberLastLogin(userId, regionId);
        } catch (Exception e) {
            log.warn("登录异常检测失败(fail-open,放行): userId={}, err={}", userId, e.getMessage());
            return new Result(RISK_LOW, List.of());
        }
        return new Result(grade(anomalies), anomalies);
    }

    /** 失败登录：按 IP 汇聚失败账号（喷洒特征采集）。fail-open。 */
    public void recordFailure(String principalHash, String clientIp) {
        if (!StringUtils.hasText(clientIp) || !StringUtils.hasText(principalHash)) {
            return;
        }
        try {
            String key = SPRAY_KEY_PREFIX + clientIp;
            redis.opsForSet().add(key, principalHash);
            redis.expire(key, SPRAY_WINDOW);
        } catch (Exception e) {
            log.warn("喷洒特征采集失败(忽略): ip={}, err={}", clientIp, e.getMessage());
        }
    }

    // ==================== 各维度 ====================

    private boolean isNewDevice(String userId, String deviceKey) {
        if (!StringUtils.hasText(deviceKey)) {
            return false;
        }
        Map<Object, Object> known = redis.opsForHash().entries(DEVICE_KEY_PREFIX + userId);
        // 画像空=首次登录，建档不算异常（与 LoginSecurity 一致）
        return !known.isEmpty() && !known.containsKey(deviceKey);
    }

    private boolean isNewRegion(String userId, Integer regionId) {
        if (regionId == null) {
            return false;
        }
        Map<Object, Object> regions = redis.opsForHash().entries(REGION_KEY_PREFIX + userId);
        return !regions.isEmpty() && !regions.containsKey(String.valueOf(regionId));
    }

    private boolean isImpossibleTravel(String userId, Integer regionId) {
        if (regionId == null) {
            return false;
        }
        String raw = redis.opsForValue().get(LAST_KEY_PREFIX + userId);
        LastLogin last = LastLogin.parse(raw);
        return isImpossibleTravel(last, regionId, System.currentTimeMillis());
    }

    private boolean isSprayingIp(String clientIp) {
        if (!StringUtils.hasText(clientIp)) {
            return false;
        }
        Long distinct = redis.opsForSet().size(SPRAY_KEY_PREFIX + clientIp);
        return distinct != null && distinct >= SPRAY_DISTINCT_THRESHOLD;
    }

    private void rememberLastLogin(String userId, Integer regionId) {
        if (regionId == null) {
            return;
        }
        redis.opsForValue().set(LAST_KEY_PREFIX + userId,
                regionId + ":" + System.currentTimeMillis(), LAST_LOGIN_TTL);
    }

    // ==================== 纯逻辑（可单测） ====================

    /** 上次成功登录快照。 */
    record LastLogin(Integer regionId, long atMillis) {
        static LastLogin parse(String raw) {
            if (raw == null || raw.indexOf(':') < 0) {
                return null;
            }
            try {
                int i = raw.indexOf(':');
                return new LastLogin(Integer.parseInt(raw.substring(0, i)), Long.parseLong(raw.substring(i + 1)));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** 不可能行程：有上次记录、跨省、且间隔小于阈值。 */
    static boolean isImpossibleTravel(LastLogin last, Integer currentRegion, long nowMillis) {
        if (last == null || last.regionId() == null || currentRegion == null) {
            return false;
        }
        if (last.regionId().equals(currentRegion)) {
            return false;
        }
        long elapsed = nowMillis - last.atMillis();
        return elapsed >= 0 && elapsed < IMPOSSIBLE_TRAVEL_WINDOW.toMillis();
    }

    /** 风险定级。 */
    static String grade(List<String> anomalies) {
        boolean spray = anomalies.contains(PASSWORD_SPRAY);
        boolean travel = anomalies.contains(IMPOSSIBLE_TRAVEL);
        boolean newDevice = anomalies.contains(NEW_DEVICE);
        boolean newRegion = anomalies.contains(NEW_REGION);
        if (spray || travel || (newDevice && newRegion)) {
            return RISK_HIGH;
        }
        if (newDevice || newRegion) {
            return RISK_MEDIUM;
        }
        return RISK_LOW;
    }

    /** 登录标识摘要（喷洒关联/审计用）。 */
    public static String principalHash(String principal) {
        return StringUtils.hasText(principal) ? DigestUtils.sha256Hex(principal.trim()) : null;
    }
}
