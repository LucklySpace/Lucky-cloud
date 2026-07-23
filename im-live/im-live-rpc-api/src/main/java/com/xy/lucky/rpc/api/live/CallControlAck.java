package com.xy.lucky.rpc.api.live;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serial;
import java.io.Serializable;

/**
 * 呼叫控制意图的同步受理结果。
 *
 * <p>只回答「状态机是否接受了这个意图」；接受后的权威状态经 {@code call.state} 推送异步下发，
 * 调用方（im-message）不应据此更新任何通话状态。被拒绝的意图属于正常竞态
 * （如 cancel 撞上已 accept 的会话），调用方记日志即可，不应回推发送失败。</p>
 */
@Getter
@ToString
@NoArgsConstructor
@AllArgsConstructor
public class CallControlAck implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 意图已被状态机接受并完成转移。 */
    public static final String CODE_OK = "ok";
    /** 会话不存在（从未发起或已清理）。 */
    public static final String CODE_NOT_FOUND = "not_found";
    /** 会话已终结，意图落空（正常竞态，如 cancel 晚于对端 hangup）。 */
    public static final String CODE_ENDED = "ended";
    /** 当前状态不允许该转移（如对 ACTIVE 会话再 accept）。 */
    public static final String CODE_ILLEGAL_STATE = "illegal_state";
    /** 操作者不是该会话参与者或角色不符（如被叫发 cancel）。 */
    public static final String CODE_FORBIDDEN = "forbidden";
    /** 已存在进行中的会话，start 被拒。 */
    public static final String CODE_BUSY = "busy";
    /** 新呼叫被准入闸拒绝（封禁/非好友/被拉黑/禁言）——需回推 SEND_FAILED 告知主叫，区别于正常竞态。 */
    public static final String CODE_REJECTED = "rejected";

    private boolean accepted;
    private String code;
    private String message;

    public static CallControlAck ok() {
        return new CallControlAck(true, CODE_OK, null);
    }

    public static CallControlAck rejected(String code, String message) {
        return new CallControlAck(false, code, message);
    }
}
