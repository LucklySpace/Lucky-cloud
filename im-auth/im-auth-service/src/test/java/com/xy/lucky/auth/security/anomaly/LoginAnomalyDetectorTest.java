package com.xy.lucky.auth.security.anomaly;

import com.xy.lucky.auth.security.anomaly.LoginAnomalyDetector.LastLogin;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登录异常检测纯逻辑：不可能行程判定与风险定级。
 */
class LoginAnomalyDetectorTest {

    private static final long NOW = 1_760_000_000_000L;

    // ==================== 不可能行程 ====================

    @Test
    void impossibleTravelWhenCrossRegionWithinWindow() {
        LastLogin last = new LastLogin(110000, NOW - Duration.ofMinutes(10).toMillis());
        assertThat(LoginAnomalyDetector.isImpossibleTravel(last, 440000, NOW)).isTrue();
    }

    @Test
    void notImpossibleWhenSameRegion() {
        LastLogin last = new LastLogin(110000, NOW - Duration.ofMinutes(10).toMillis());
        assertThat(LoginAnomalyDetector.isImpossibleTravel(last, 110000, NOW)).isFalse();
    }

    @Test
    void notImpossibleWhenBeyondWindow() {
        LastLogin last = new LastLogin(110000, NOW - Duration.ofHours(2).toMillis());
        assertThat(LoginAnomalyDetector.isImpossibleTravel(last, 440000, NOW)).isFalse();
    }

    @Test
    void notImpossibleWhenNoHistoryOrUnknownRegion() {
        assertThat(LoginAnomalyDetector.isImpossibleTravel(null, 440000, NOW)).isFalse();
        LastLogin last = new LastLogin(110000, NOW - 1000);
        assertThat(LoginAnomalyDetector.isImpossibleTravel(last, null, NOW)).isFalse();
    }

    @Test
    void lastLoginParseRoundTrip() {
        LastLogin parsed = LastLogin.parse("440000:1760000000000");
        assertThat(parsed).isNotNull();
        assertThat(parsed.regionId()).isEqualTo(440000);
        assertThat(parsed.atMillis()).isEqualTo(1_760_000_000_000L);
        assertThat(LastLogin.parse(null)).isNull();
        assertThat(LastLogin.parse("garbage")).isNull();
    }

    // ==================== 风险定级 ====================

    @Test
    void gradeLowWhenNoAnomaly() {
        assertThat(LoginAnomalyDetector.grade(List.of())).isEqualTo(LoginAnomalyDetector.RISK_LOW);
    }

    @Test
    void gradeMediumForSingleSignal() {
        assertThat(LoginAnomalyDetector.grade(List.of(LoginAnomalyDetector.NEW_DEVICE)))
                .isEqualTo(LoginAnomalyDetector.RISK_MEDIUM);
        assertThat(LoginAnomalyDetector.grade(List.of(LoginAnomalyDetector.NEW_REGION)))
                .isEqualTo(LoginAnomalyDetector.RISK_MEDIUM);
    }

    @Test
    void gradeHighForSprayOrTravelOrCombo() {
        assertThat(LoginAnomalyDetector.grade(List.of(LoginAnomalyDetector.PASSWORD_SPRAY)))
                .isEqualTo(LoginAnomalyDetector.RISK_HIGH);
        assertThat(LoginAnomalyDetector.grade(List.of(LoginAnomalyDetector.IMPOSSIBLE_TRAVEL)))
                .isEqualTo(LoginAnomalyDetector.RISK_HIGH);
        assertThat(LoginAnomalyDetector.grade(
                List.of(LoginAnomalyDetector.NEW_DEVICE, LoginAnomalyDetector.NEW_REGION)))
                .isEqualTo(LoginAnomalyDetector.RISK_HIGH);
    }

    @Test
    void principalHashStableAndNullSafe() {
        assertThat(LoginAnomalyDetector.principalHash("13800138000"))
                .isEqualTo(LoginAnomalyDetector.principalHash(" 13800138000 "));
        assertThat(LoginAnomalyDetector.principalHash(null)).isNull();
        assertThat(LoginAnomalyDetector.principalHash("  ")).isNull();
    }
}
