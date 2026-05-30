package com.xy.lucky.message.api.vo;

import com.xy.lucky.core.model.IMSingleMessage;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "单聊消息发送响应")
public class SingleMessageSendVo implements Serializable {

    @Schema(description = "单聊消息体（含服务端回填字段）")
    private IMSingleMessage message;
}
