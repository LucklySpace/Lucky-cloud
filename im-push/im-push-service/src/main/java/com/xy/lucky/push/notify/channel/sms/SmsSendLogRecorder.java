package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.domain.po.ImSmsSendLogPo;
import com.xy.lucky.push.notify.channel.sms.PhoneNumbers.Normalized;
import com.xy.lucky.rpc.api.database.sms.ImSmsSendLogDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;

/**
 * 短信发送记录落库网关（im-push → im-database Dubbo，im-system 后台「短信管理」按此查询/统计）。
 *
 * <p><b>fail-open</b>：记录能力是审计/统计的副产物，绝不拖累发送主链路——落库任何异常均吞掉记 warn，
 * 发送成败以实际投递为准。手机号只落 SHA-256 摘要 + 脱敏串，正文/验证码永不入库。
 *
 * <p>Dubbo 引用 {@code check=false}：im-database 未就绪时 im-push 仍能启动并发短信（只是丢审计）。
 */
@Slf4j
@Component
public class SmsSendLogRecorder {

    @DubboReference(check = false)
    private ImSmsSendLogDubboService smsSendLogDubboService;

    /** 受理时落一条 ACCEPTED（含泳道/国家码/脱敏号 + 调用方上下文 scene/device/ip）。 */
    public void accept(String taskId, String phone, Normalized normalized,
                       String scene, String deviceId, String clientIp) {
        try {
            ImSmsSendLogPo log = new ImSmsSendLogPo()
                    .setTaskId(taskId)
                    .setPhoneHash(sha256Hex(phone))
                    .setPhoneMasked(maskPhone(phone))
                    .setScene(StringUtils.hasText(scene) ? truncate(scene, 32) : "NOTIFY")
                    .setDeviceId(deviceId)
                    .setClientIp(clientIp)
                    .setStatus(SmsSendStatus.ACCEPTED.name())
                    .setAttempts(0)
                    .setAcceptedAt(LocalDateTime.now());
            if (normalized != null) {
                log.setLane(normalized.domestic() ? "domestic" : "international");
                log.setCountryCode(StringUtils.hasText(normalized.countryCode()) ? normalized.countryCode() : null);
            }
            smsSendLogDubboService.record(log);
        } catch (Exception e) {
            log.warn("event=notify.sms.log action=accept status=fail-open taskId={} err={}", taskId, e.getMessage());
        }
    }

    /** 投递成功回改 SENT。 */
    public void sent(String taskId, String provider, int attempts) {
        update(taskId, new ImSmsSendLogPo()
                .setStatus(SmsSendStatus.SENT.name())
                .setChannel(provider)
                .setAttempts(attempts)
                .setSentAt(LocalDateTime.now()));
    }

    /** 投递终态失败/过期回改（DEAD/EXPIRED）。 */
    public void terminal(String taskId, SmsSendStatus status, int attempts, String errorCode, String errorMsg) {
        update(taskId, new ImSmsSendLogPo()
                .setStatus(status.name())
                .setAttempts(attempts)
                .setErrorCode(errorCode)
                .setErrorMsg(truncate(errorMsg, 256)));
    }

    private void update(String taskId, ImSmsSendLogPo fields) {
        try {
            smsSendLogDubboService.updateStatus(fields, taskId);
        } catch (Exception e) {
            log.warn("event=notify.sms.log action=update status=fail-open taskId={} status={} err={}",
                    taskId, fields.getStatus(), e.getMessage());
        }
    }

    /** 手机号脱敏（日志/死信/审计用）：前 3 后 4 保留。 */
    public static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
