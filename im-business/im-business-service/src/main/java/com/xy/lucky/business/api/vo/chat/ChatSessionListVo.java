package com.xy.lucky.business.api.vo.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 会话列表 API 响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "会话列表响应")
public class ChatSessionListVo implements Serializable {

    @Schema(description = "会话条目")
    private List<ChatSessionVo> items;
}
