package com.xy.lucky.quartz.alarm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 告警配置(前缀 {@code lucky.im.quartz.alarm})。
 *
 * <p>刻意默认「不外呼」:{@code webhookUrl} 为空即视为未配置告警通道,整条链路降级为 no-op(仅记日志)。
 * 生产按需在 Nacos 配置 webhook 地址开启——与全仓「默认零副作用、显式开启」的纪律一致。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.quartz.alarm")
public class AlarmProperties {

    /** 告警总开关(关=直接 no-op,连日志判断都省)。 */
    private boolean enabled = true;

    /** 告警 Webhook 地址(POST JSON);为空即视为未配置通道 → no-op。 */
    private String webhookUrl = "";

    /** HTTP 连接/请求超时(毫秒):给足小值,告警外呼绝不拖住调度线程。 */
    private int timeoutMs = 3000;

    /**
     * 是否同时经 im-push 统一通知中心发告警邮件(收件人 = 任务的 alarmEmail,逗号分隔;模板 {@code job.alarm} EMAIL 渠道)。
     * 默认开:任务没填 alarmEmail 就自然不发,无副作用;im-push 不在线时受理失败只记日志。
     */
    private boolean notifyCenterEnabled = true;

    /** 通知中心模板 code。 */
    private String notifyTemplateCode = "job.alarm";
}
