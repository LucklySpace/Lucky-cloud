package com.xy.lucky.translation.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "翻译记录分页查询")
public class TranslationPageQuery {

    @Schema(description = "页码")
    private long current = 1;

    @Schema(description = "每页数量")
    private long size = 20;

    @Schema(description = "消息 ID")
    private String messageId;

    @Schema(description = "目标语言")
    private String targetLang;

    @Schema(description = "供应商")
    private String provider;

    @Schema(description = "状态")
    private String status;
}
