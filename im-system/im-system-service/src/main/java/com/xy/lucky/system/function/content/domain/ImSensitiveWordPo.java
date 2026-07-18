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
@TableName("im_sensitive_word")
public class ImSensitiveWordPo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("word")
    private String word;

    @TableField("type_id")
    private Long typeId;

    @TableField("match_type")
    private Short matchType;

    @TableField("replace_word")
    private String replaceWord;

    @TableField("status")
    private Short status;

    @TableField("hit_count")
    private Long hitCount;
}
