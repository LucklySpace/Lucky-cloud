package com.xy.lucky.message.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 确认人不在请求体里：由网关注入的 X-User-Id 决定，防止替他人 ACK 清空其离线消息。
 */
@Data
@Schema(description = "消息 ACK 请求")
public class MessageAckDto implements Serializable {

    @NotNull(message = "messageId 不能为空")
    @Schema(description = "消息 ID")
    private Long messageId;

    /**
     * 可选：本端 deviceType（android/ios/mac/win/linux/web）。per-device 同步开启时据此从对应设备槽的
     * 同步队列删除该消息，让 per-device 队列自清（否则只能靠 TTL、每次重连重投整批）；未开启/不传时无副作用。
     */
    @Schema(description = "本端设备类型（per-device ACK 用，可空）")
    private String deviceType;
}
