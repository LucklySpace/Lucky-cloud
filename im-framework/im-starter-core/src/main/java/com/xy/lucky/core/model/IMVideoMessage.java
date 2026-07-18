package com.xy.lucky.core.model;

import com.xy.lucky.core.enums.IMessageType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 音视频通话信令消息（走 {@code VIDEO_MESSAGE(1002)} 信封）。
 * 发送人 {@code fromId} 复用基类 {@link IMessage}，此处不再重复声明；
 * 具体动作（发起/接听/挂断/candidate…）由 {@code type} 区分（见客户端 CallType，码值 700-708）。
 */
@Data
@Accessors(chain = true)
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class IMVideoMessage extends IMessage implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 接收人 ID
     */
    private String toId;

    /**
     * 通话房间号。主被叫据此加入同一 im-meet 房间并拿到媒体会话（provider + token/URL）。
     * 1:1 缺省由服务端按 {@code p2p-<两 id 字典序>} 补全（与客户端 buildP2PLiveKitRoomId 一致）；群聊为 groupId。
     */
    private String roomId;

    /**
     * 信令/媒体地址（SDP、candidate 或媒体 URL 等）。
     * 注：provider 模式下媒体由 SRS/LiveKit 直连，SDP/candidate 不再经此中转，仅保留兼容字段。
     */
    private String url;

    /**
     * 通话动作子类型（对应客户端 CallType，700-708）
     */
    private Integer type;

    /**
     * 消息信封类型
     */
    private Integer messageType = IMessageType.VIDEO_MESSAGE.getCode();
}
