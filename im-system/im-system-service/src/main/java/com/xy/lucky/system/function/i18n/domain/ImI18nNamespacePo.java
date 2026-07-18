package com.xy.lucky.system.function.i18n.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_i18n_namespace")
public class ImI18nNamespacePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String namespaceCode;
    private String namespaceName;
    private String appCode;
    private String description;
    private Integer sortOrder;
    private Short status;
    private String creator;
    private LocalDateTime createTime;
    private String updater;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
