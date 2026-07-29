package com.xy.lucky.translation.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_message_translation")
public class MessageTranslationPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String messageId;
    private String sourceLang;
    private String targetLang;
    private String sourceTextHash;
    private String translatedText;
    private String provider;
    private String providerCode;
    private String modelName;
    private String style;
    private String status;
    private String failReason;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
