package com.xy.lucky.system.function.i18n.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_i18n_bundle")
public class ImI18nBundlePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long namespaceId;
    private String localeCode;
    private Integer versionNo;
    private Short releaseStatus;
    private Integer entryCount;
    private String bundleHash;
    private String bundleJson;
    private LocalDateTime publishTime;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
