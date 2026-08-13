package com.xy.lucky.system.function.dictionary.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("sys_dict_item")
public class SysDictItemPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long typeId;
    private String label;
    private String value;
    private String description;
    private String tagType;
    private Integer sortOrder;
    private Integer defaultItem;
    private Integer status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer deleted;
}
