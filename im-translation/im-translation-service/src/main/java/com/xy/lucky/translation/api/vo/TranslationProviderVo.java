package com.xy.lucky.translation.api.vo;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@Schema(description = "翻译供应商状态")
public class TranslationProviderVo {
    private TranslationProviderType provider;
    private String providerCode;
    private boolean enabled;
    private String modelName;
    private String endpoint;
}
