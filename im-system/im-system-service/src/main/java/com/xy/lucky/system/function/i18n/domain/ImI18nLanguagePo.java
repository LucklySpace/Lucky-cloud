package com.xy.lucky.system.function.i18n.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_i18n_language")
public class ImI18nLanguagePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String localeCode;
    private String languageName;
    private String nativeName;
    private String regionCode;
    private String direction;
    private String fallbackLocale;
    private Boolean defaultLocale;
    private Integer sortOrder;
    private Short status;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
