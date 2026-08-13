package com.xy.lucky.auth.security.anomaly;

import com.xy.lucky.auth.service.LoginSecurityService.LoginContext;
import com.xy.lucky.domain.po.ImLoginAuditPo;
import com.xy.lucky.rpc.api.database.loginaudit.ImLoginAuditDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 登录审计落库网关（im-auth → im-database Dubbo）。
 *
 * <p><b>fail-open</b>：审计是安全信号的副产物，绝不拖累登录主链路——落库异常吞掉记 warn。
 * 登录标识只落 SHA-256 摘要（{@link LoginAnomalyDetector#principalHash}），密码/验证码不入库。
 */
@Slf4j
@Component
public class LoginAuditRecorder {

    @DubboReference(check = false)
    private ImLoginAuditDubboService loginAuditDubboService;

    /** 成功登录（附异常检测结果）。 */
    public void success(String userId, String principal, String authType, LoginContext ctx,
                        LoginAnomalyDetector.Result anomaly) {
        ImLoginAuditPo po = base(principal, authType, ctx)
                .setUserId(parseLong(userId))
                .setResult("SUCCESS")
                .setRiskLevel(anomaly != null ? anomaly.riskLevel() : LoginAnomalyDetector.RISK_LOW)
                .setAnomalies(anomaly != null ? anomaly.anomaliesCsv() : null);
        save(po);
    }

    /** 触发二次验证挑战（风险已知：新设备/新省份）。 */
    public void challenge(String userId, String principal, String authType, LoginContext ctx, String reason) {
        ImLoginAuditPo po = base(principal, authType, ctx)
                .setUserId(parseLong(userId))
                .setResult("CHALLENGE")
                .setRiskLevel(LoginAnomalyDetector.RISK_MEDIUM)
                .setAnomalies(reason);
        save(po);
    }

    /** 失败登录（userId 无法确定；principal 输入哈希关联喷洒）。 */
    public void failure(String principal, String authType, String clientIp, String failCode) {
        ImLoginAuditPo po = new ImLoginAuditPo()
                .setPrincipalHash(LoginAnomalyDetector.principalHash(principal))
                .setAuthType(authType)
                .setClientIp(clientIp)
                .setResult("FAIL")
                .setFailCode(failCode)
                .setRiskLevel(LoginAnomalyDetector.RISK_LOW)
                .setLoginTime(LocalDateTime.now());
        save(po);
    }

    /** 用户最近成功登录历史（会话/设备治理与自助安全用）。fail-open 返回空。 */
    public List<ImLoginAuditPo> recentByUser(Long userId, int limit) {
        try {
            return loginAuditDubboService.recentByUser(userId, limit);
        } catch (Exception e) {
            log.warn("查询登录历史失败: userId={}, err={}", userId, e.getMessage());
            return List.of();
        }
    }

    private ImLoginAuditPo base(String principal, String authType, LoginContext ctx) {
        return new ImLoginAuditPo()
                .setPrincipalHash(LoginAnomalyDetector.principalHash(principal))
                .setAuthType(authType)
                .setClientIp(ctx != null ? ctx.clientIp() : null)
                .setRegionId(ctx != null ? ctx.regionId() : null)
                .setDeviceKey(ctx != null ? ctx.deviceKey() : null)
                .setDeviceName(ctx != null ? ctx.deviceName() : null)
                .setDeviceType(ctx != null ? ctx.deviceType() : null)
                .setLoginTime(LocalDateTime.now());
    }

    private void save(ImLoginAuditPo po) {
        try {
            loginAuditDubboService.record(po);
        } catch (Exception e) {
            log.warn("登录审计落库失败(fail-open): result={}, err={}", po.getResult(), e.getMessage());
        }
    }

    private static Long parseLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
