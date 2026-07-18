package com.xy.lucky.business.api.dto.sticker;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 批量查询表情详情入参。
 */
@Data
@Schema(name = "StickerBatchDto", description = "批量查询表情详情：一次解析多条表情消息的 id")
public class StickerBatchDto {

    @Schema(description = "表情 id 列表")
    private List<String> ids;
}
