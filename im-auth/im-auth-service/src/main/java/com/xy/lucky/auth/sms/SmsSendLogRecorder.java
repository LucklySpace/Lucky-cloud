package com.xy.lucky.auth.sms;

import com.xy.lucky.domain.po.ImSmsSendLogPo;
import com.xy.lucky.rpc.api.database.sms.ImSmsSendLogDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 短信发送记录落库网关（im-auth → im-database Dubbo）。
 *
 * <p><b>fail-open</b>：记录能力是审计/统计的副产物，绝不拖累发送主链路——落库任何异常均吞掉记 warn，
 * 发送成败以实际投递为准。手机号只落 SHA-256 摘要 + 脱敏串，验证码永不入库。
 *
 * <p>Dubbo 引用 {@code check=false}：im-database 未就绪时 im-auth 仍能启动并发短信（只是丢审计），
 * 与「配置面/审计面故障不影响发送」的一贯取舍一致。
 */
@Slf4j
@Component
public class SmsSendLogRecorder {

    @DubboReference(check = false)
    private ImSmsSendLogDubboService smsSendLogDubboService;

    private final SmsRuntimeConfig runtimeConfig;

    public SmsSendLogRecorder(SmsRuntimeConfig runtimeConfig) {
        this.runtimeConfig = runtimeConfig;
    }

    /** 受理时落一条 ACCEPTED（含泳道/国家码/脱敏号等上下文）。 */
    public void accept(String taskId, String phone, String scene, String deviceId, String clientIp) {
        try {
            ImSmsSendLogPo log = new ImSmsSendLogPo()
                    .setTaskId(taskId)
                    .setPhoneHash(DigestUtils.sha256Hex(phone))
                    .setPhoneMasked(SmsSendWorker.maskPhone(phone))
                    .setScene(StringUtils.hasText(scene) ? scene : "LOGIN")
                    .setDeviceId(deviceId)
                    .setClientIp(clientIp)
                    .setStatus(SmsSendStatus.ACCEPTED.name())
                    .setAttempts(0)
                    .setAcceptedAt(LocalDateTime.now());
            applyLane(log, phone);
            smsSendLogDubboService.record(log);
        } catch (Exception e) {
            log.warn("短信发送记录受理落库失败(fail-open,不影响发送): taskId={}, err={}", taskId, e.getMessage());
        }
    }

    /** 投递成功回改 SENT。 */
    public void sent(String taskId, String channel, int attempts) {
        update(taskId, new ImSmsSendLogPo()
                .setStatus(SmsSendStatus.SENT.name())
                .setChannel(channel)
                .setAttempts(attempts)
                .setSentAt(LocalDateTime.now()));
    }

    /** 投递终态失败/过期回改（DEAD/EXPIRED）。 */
    public void terminal(String taskId, SmsSendStatus status, int attempts, String errorCode, String errorMsg) {
        update(taskId, new ImSmsSendLogPo()
                .setStatus(status.name())
                .setAttempts(attempts)
                .setErrorCode(errorCode)
                .setErrorMsg(truncate(errorMsg)));
    }

    private void update(String taskId, ImSmsSendLogPo fields) {
        try {
            smsSendLogDubboService.updateStatus(fields, taskId);
        } catch (Exception e) {
            log.warn("短信发送记录状态回写失败(fail-open): taskId={}, status={}, err={}",
                    taskId, fields.getStatus(), e.getMessage());
        }
    }

    private void applyLane(ImSmsSendLogPo log, String phone) {
        try {
            SmsChannelRouter.Normalized n = SmsChannelRouter.normalize(phone, runtimeConfig.defaultCountryCode());
            log.setLane(n.domestic() ? "domestic" : "international");
            log.setCountryCode(StringUtils.hasText(n.countryCode()) ? n.countryCode() : null);
        } catch (Exception ignore) {
            // 号码归一化失败不阻断记录:lane 留空,不影响审计主体
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 256 ? s : s.substring(0, 256);
    }
}
