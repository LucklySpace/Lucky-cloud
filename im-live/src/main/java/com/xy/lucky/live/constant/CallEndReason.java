package com.xy.lucky.live.constant;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 通话离开/结束原因的<b>唯一权威定义</b>。
 *
 * <p>wire string 与移动端 {@code CallLeaveReason}、lucky-client {@code CallLeaveReason} 逐字对齐。
 * 此前这些字符串散落在三处（{@link Constants}、{@code CallRoomManager}、{@code CallMessageNotifier}
 * 甚至各自重复了一份），容易漂移；现统一收敛到这里，其余各处引用本枚举的 {@link #wire()}。</p>
 */
public enum CallEndReason {
    /** 已接通后正常挂断 */
    HANGUP("hangup"),
    /** 主叫在对方接听前主动取消 */
    CANCEL("cancel"),
    /** 被叫拒绝 */
    REJECT("reject"),
    /** 振铃无人接听（客户端振铃超时） */
    TIMEOUT("timeout"),
    /** 服务端默认/正常离开（无显式原因） */
    NORMAL("normal"),
    /** 连接断开 / 心跳超时（服务端侧探测） */
    DISCONNECT("disconnect");

    private final String wire;

    CallEndReason(String wire) {
        this.wire = wire;
    }

    /** 客户端 leave 报文里携带的原因字符串。 */
    public String wire() {
        return wire;
    }

    private static final Map<String, CallEndReason> BY_WIRE =
            Stream.of(values()).collect(Collectors.toMap(CallEndReason::wire, r -> r));

    /** 解析客户端上报的原因；null/空/未知一律回退为 {@link #NORMAL}（保守，不臆造语义）。 */
    public static CallEndReason fromWire(String wire) {
        if (wire == null) {
            return NORMAL;
        }
        return BY_WIRE.getOrDefault(wire, NORMAL);
    }
}
