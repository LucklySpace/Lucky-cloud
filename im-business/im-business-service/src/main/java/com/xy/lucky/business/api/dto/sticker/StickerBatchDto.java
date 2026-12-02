package com.xy.lucky.business.api.dto.sticker;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量查询表情详情入参。
 */
@Data
@Schema(name = "StickerBatchDto", description = "批量查询表情详情：一次解析多条表情消息的 id")
public class StickerBatchDto {

    /** 单次最多 200 个：防超大 IN 查询/超大响应，客户端合并解析一屏消息足够。 */
    @Size(max = 200, message = "单次最多查询 200 个表情")
    @Schema(description = "表情 id 列表（最多 200 个）")
    private List<String> ids;
}
