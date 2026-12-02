package com.xy.lucky.push.notify.channel.email;

import com.xy.lucky.domain.po.ImEmailSendLogPo;
import com.xy.lucky.rpc.api.database.email.ImEmailSendLogDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 邮件发送记录落库网关（im-push → im-database Dubbo，im-system 后台「邮件管理」按此查询/统计）。
 *
 * <p><b>fail-open</b>：审计不拖累发送——落库异常吞掉记 warn。邮箱只落 SHA-256（小写归一）+ 脱敏串，
 * 正文（可能含验证码）永不入库，只落主题。{@code check=false}：im-database 未就绪不影响启动与发信。</p>
 */
@Slf4j
@Component
public class EmailSendLogRecorder {

    @DubboReference(check = false)
    private ImEmailSendLogDubboService emailSendLogDubboService;

    public void record(String taskId, String email, String templateCode, String scene, String subject,
                       boolean sent, String errorMsg) {
        try {
            ImEmailSendLogPo log = new ImEmailSendLogPo()
                    .setTaskId(taskId)
                    .setEmailHash(sha256Hex(normalize(email)))
                    .setEmailMasked(maskEmail(email))
                    .setTemplateCode(truncate(templateCode, 64))
                    .setScene(StringUtils.hasText(scene) ? truncate(scene, 32) : "NOTIFY")
                    .setSubject(truncate(subject, 255))
                    .setStatus(sent ? "SENT" : "FAILED")
                    .setErrorMsg(truncate(errorMsg, 256))
                    .setSentAt(sent ? LocalDateTime.now() : null);
            emailSendLogDubboService.record(log);
        } catch (Exception e) {
            log.warn("event=notify.email.log action=record status=fail-open taskId={} err={}", taskId, e.getMessage());
        }
    }

    /** 邮箱归一（trim + 小写）：同一地址不同大小写落同一哈希，后台按明文查询时同样归一。 */
    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** 邮箱脱敏：本地部分保留首尾各 1 字符（≤2 字符则全遮），域名保留。 */
    public static String maskEmail(String email) {
        String e = email == null ? "" : email.trim();
        int at = e.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = e.substring(0, at);
        String domain = e.substring(at);
        String masked = local.length() <= 2
                ? "*".repeat(local.length())
                : local.charAt(0) + "***" + local.charAt(local.length() - 1);
        return masked + domain;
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
