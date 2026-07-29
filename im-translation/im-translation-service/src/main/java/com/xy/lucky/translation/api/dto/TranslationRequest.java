package com.xy.lucky.translation.api.dto;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "翻译请求")
public class TranslationRequest {

    @Schema(description = "消息 ID；有值时会持久缓存")
    private String messageId;

    @NotBlank
    @Size(max = 5000)
    @Schema(description = "原文")
    private String text;

    @Schema(description = "源语言；空值自动识别")
    private String sourceLang;

    @NotBlank
    @Schema(description = "目标语言")
    private String targetLang;

    @Schema(description = "翻译风格：DEFAULT/BUSINESS/CASUAL/FORMAL")
    private String style;

    @Schema(description = "指定翻译供应商")
    private TranslationProviderType provider;

    @Schema(description = "自定义供应商编码；用于区分多套自建翻译中间件")
    private String providerCode;

    @Schema(description = "是否强制重新翻译")
    private Boolean refresh = false;
}
