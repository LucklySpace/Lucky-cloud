package com.xy.lucky.system.function.content.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("im_sensitive_word_type")
public class ImSensitiveWordTypePo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("type_code")
    private String typeCode;

    @TableField("type_name")
    private String typeName;

    @TableField("action_type")
    private Short actionType;

    @TableField("level")
    private Integer level;

    @TableField("description")
    private String description;

    @TableField("status")
    private Short status;
}
