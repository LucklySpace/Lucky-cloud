package com.xy.lucky.core.model;

import com.xy.lucky.core.enums.IMCallSignalType;
import com.xy.lucky.core.enums.IMessageType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 服务端权威通话状态帧 {@code call.state}（server-authored，下行）。
 *
 * <p>1:1 权威状态机的唯一下行载体：im-live 每次状态转移后经消息推送
 * 下发到通话双方的 IM 主连接。承载在 {@link IMessageType#VIDEO_MESSAGE}(1002) 信封里、
 * 以 {@code type=710}（{@link IMCallSignalType#CALL_STATE}）标识——旧端忽略未知 type，天然兼容。</p>
 *
 * <p><b>乱序防护：</b>{@code seq} 按会话单调递增，客户端收到 {@code seq <= 已应用 seq} 的帧直接丢弃，
 * 推送链路即使乱序也不会用旧状态覆盖新状态。</p>
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IMCallState implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 会话状态：呼叫已发出（等待被叫端弹铃回执）。 */
    public static final String STATE_INVITING = "INVITING";
    /** 会话状态：被叫端已振铃。 */
    public static final String STATE_RINGING = "RINGING";
    /** 会话状态：被叫已接受，双方接入媒体中。 */
    public static final String STATE_ESTABLISHING = "ESTABLISHING";
    /** 会话状态：双方媒体已接通。 */
    public static final String STATE_ACTIVE = "ACTIVE";
    /** 会话状态：已结束（终态，endReason 给出口径）。 */
    public static final String STATE_ENDED = "ENDED";

    /** 信封类型（固定 1002）。 */
    @Builder.Default
    private Integer messageType = IMessageType.VIDEO_MESSAGE.getCode();

    /** 子信令类型（固定 710，见 {@link IMCallSignalType#CALL_STATE}）。 */
    @Builder.Default
    private Integer type = IMCallSignalType.CALL_STATE.getCode();

    /** 会话 key：1:1 为 {@code p2p-<两 id 字典序>}，群通话为 groupId。 */
    private String roomId;

    /**
     * 本通电话的唯一实例 id（服务端生成）。同一 roomId 连续两通电话的 {@code seq} 各自从头递增，
     * 客户端必须按 {@code callId} 为单位做 seq 乱序防护，换 callId 即重置游标。
     */
    private String callId;

    /** 单调递增版本号（callId 内单调），客户端据此丢弃过期帧。 */
    private Long seq;

    /** 会话级状态（STATE_* 之一）。 */
    private String sessionState;

    /** 每个参与者的子状态。 */
    private List<Participant> participants;

    /** 发起人（主叫）。 */
    private String initiatorId;

    /** 媒体类型：video / voice（与 CDR、通话记录气泡同口径）。 */
    private String mediaType;

    /** 仅 ENDED 帧携带：{@link com.xy.lucky.core.enums.IMCallResult} 码。 */
    private Integer endReason;

    /** 服务端出帧时间（epoch millis），供客户端观测链路时延。 */
    private Long timestamp;

    /** 参与者子状态。 */
    @Data
    @Accessors(chain = true)
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Participant implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        public static final String INVITED = "INVITED";
        public static final String RINGING = "RINGING";
        public static final String ACCEPTED = "ACCEPTED";
        public static final String CONNECTING = "CONNECTING";
        public static final String CONNECTED = "CONNECTED";
        public static final String LEFT = "LEFT";
        public static final String REJECTED = "REJECTED";
        public static final String TIMEOUT = "TIMEOUT";

        private String userId;
        private String state;
    }

}
