package com.xy.lucky.message.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "消息历史列表响应")
public class MessageHistoryListVo implements Serializable {

    @Schema(description = "消息记录列表（API 视图）")
    private List<MessageRecordVo> items;
}
