package com.xy.lucky.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 音视频通话子信令（{@link IMessageType#VIDEO_MESSAGE}(1002) 信封内 body 的 {@code type}）。
 *
 * <p>与客户端 constants/CallType.ts、lucky-mobile CallType 逐码对齐；700-708 为历史客户端意图码，
 * 709/710 为权威状态机信令：709 是被叫「已振铃」回执（上行），
 * 710 是服务端权威状态帧 {@code call.state}（下行，见 {@link com.xy.lucky.core.model.IMCallState}）。
 * 旧端对未知 type 直接忽略，天然兼容。</p>
 */
@Getter
@AllArgsConstructor
public enum IMCallSignalType {

    START_AUDIO_CALL(700, "发起语音通话"),
    START_VIDEO_CALL(701, "发起视频通话"),
    ACCEPT(702, "接受通话"),
    REJECT(703, "拒绝通话"),
    CANCEL(704, "取消通话"),
    FAILED(705, "通话失败"),
    HANGUP(706, "挂断通话"),
    /** provider 模式下媒体直连 SFU，不再承载 candidate，仅保留历史码值。 */
    CANDIDATE(707, "同步 candidate"),
    OFFLINE(708, "对方离线"),
    /** 被叫端来电 UI 已弹出的回执（上行）——驱动会话 INVITING → RINGING。 */
    RINGING(709, "被叫已振铃"),
    /** 服务端权威状态帧 call.state（下行，server-authored）。 */
    CALL_STATE(710, "权威通话状态"),
    /** 查询权威状态（上行）：断线重连/久无帧时拉当前快照，服务端向本人重发最新帧。 */
    STATE_SYNC(711, "查询权威状态"),
    /** 通话中切到语音（上行，对齐微信）：会话 mediaType 降级为 voice，双方关摄像头。 */
    SWITCH_TO_VOICE(712, "切到语音");

    private static final Map<Integer, IMCallSignalType> CODE_MAP =
            Stream.of(values()).collect(Collectors.toMap(IMCallSignalType::getCode, e -> e));

    private final Integer code;
    private final String description;

    /** 未知/空码返回 null（上层按「忽略未知信令」处理，不臆造语义）。 */
    public static IMCallSignalType fromCode(Integer code) {
        return code == null ? null : CODE_MAP.get(code);
    }
}
