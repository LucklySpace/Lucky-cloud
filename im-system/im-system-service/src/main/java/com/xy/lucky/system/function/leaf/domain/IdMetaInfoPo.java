package com.xy.lucky.system.function.leaf.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("id_meta_info")
public class IdMetaInfoPo {

    @TableId("id")
    private String id;

    @TableField("max_id")
    private Long maxId;

    @TableField("step")
    private Integer step;

    @TableField("update_time")
    private LocalDateTime updateTime;

    @Version
    @TableField("version")
    private Integer version;
}
