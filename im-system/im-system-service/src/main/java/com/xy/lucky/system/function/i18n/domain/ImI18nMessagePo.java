package com.xy.lucky.system.function.i18n.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_i18n_message")
public class ImI18nMessagePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long namespaceId;
    private String messageKey;
    private String localeCode;
    private String messageValue;
    private String sourceValue;
    private String valueType;
    private Short translateStatus;
    private Short reviewStatus;
    private String versionHash;
    private String translatedBy;
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime publishedAt;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
