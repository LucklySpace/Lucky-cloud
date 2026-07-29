package com.xy.lucky.translation.api.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "翻译记录")
public class TranslationVo {
    private Long id;
    private String messageId;
    private String sourceLang;
    private String targetLang;
    private String translatedText;
    private String provider;
    private String providerCode;
    private String modelName;
    private String style;
    private String status;
    private String failReason;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
