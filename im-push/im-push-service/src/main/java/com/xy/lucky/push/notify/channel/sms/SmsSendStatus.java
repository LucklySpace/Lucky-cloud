package com.xy.lucky.push.notify.channel.sms;

/**
 * 短信发送记录状态（与 im_sms_send_log.status 一致）。
 */
public enum SmsSendStatus {
    /** 通知中心已受理，任务入 outbox，尚未投递。 */
    ACCEPTED,
    /** 已经某服务商成功发出。 */
    SENT,
    /** 一轮渠道链失败，仍在重试窗口内。 */
    FAILED,
    /** 终态失败（重试耗尽或确定性失败），进死信。 */
    DEAD,
    /** 积压超过投递时效，弃投。 */
    EXPIRED
}
