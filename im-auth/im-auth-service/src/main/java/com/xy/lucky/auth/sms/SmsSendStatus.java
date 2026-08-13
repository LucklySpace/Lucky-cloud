package com.xy.lucky.auth.sms;

/**
 * 短信发送记录状态（与 im_sms_send_log.status 一致）。
 */
public enum SmsSendStatus {
    /** 主链路已受理，任务入 outbox，尚未投递。 */
    ACCEPTED,
    /** 已经某渠道成功发出。 */
    SENT,
    /** 一轮渠道链失败，仍在重试窗口内。 */
    FAILED,
    /** 终态失败（重试耗尽或确定性失败），进死信。 */
    DEAD,
    /** 积压超过验证码 TTL，弃投。 */
    EXPIRED
}
