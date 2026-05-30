package com.xy.lucky.message.api.vo;

import com.xy.lucky.core.model.IMGroupMessage;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群聊消息发送响应（回填序列号等）")
public class GroupMessageSendVo implements Serializable {

    @Schema(description = "群聊消息体（含服务端回填字段）")
    private IMGroupMessage message;
}
