package com.xy.lucky.message.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@Schema(description = "消息历史列表响应")
public class MessageHistoryListVo implements Serializable {

    public MessageHistoryListVo(List<MessageRecordVo> items) {
        this.items = items;
    }

    public MessageHistoryListVo(List<MessageRecordVo> items, Long nextSequence, Long maxSequence, Boolean hasMore) {
        this.items = items;
        this.nextSequence = nextSequence;
        this.maxSequence = maxSequence;
        this.hasMore = hasMore;
    }

    @Schema(description = "消息记录列表（API 视图）")
    private List<MessageRecordVo> items;

    @Schema(description = "本次返回的最后一条会话序列；下次增量拉取传 minSequence=该值")
    private Long nextSequence;

    @Schema(description = "服务端当前最大会话序列")
    private Long maxSequence;

    @Schema(description = "是否还有更多历史消息")
    private Boolean hasMore;
}
