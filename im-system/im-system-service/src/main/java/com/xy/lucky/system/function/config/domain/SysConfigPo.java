package com.xy.lucky.system.function.config.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
@TableName("sys_config")
public class SysConfigPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String configKey;
    private String configName;
    private String category;
    private String scope;
    private Integer clientVisible;
    private String valueType;
    private String configValue;
    private String defaultValue;
    private String options;
    private Integer status;
    private Integer builtIn;
    private String description;
    private Long createdBy;
    private Long updatedBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer deleted;
}
