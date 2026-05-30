package com.xy.lucky.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class BasePo implements Serializable {

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;

    /**
     * 分片键预留
     */
    @TableField(value = "shard_key")
    private Long shardKey;

    /**
     * 创建者
     */
    @TableField(value = "creator", fill = FieldFill.INSERT)
    private String creator;

    /**
     * 创建时间
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新者
     */
    @TableField(value = "updater", fill = FieldFill.INSERT_UPDATE)
    private String updater;

    /**
     * 更新时间
     */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 是否删除（软删除）
     */
    @TableLogic(value = "false", delval = "true")
    @TableField(value = "deleted")
    private Boolean deleted;

    /**
     * 删除时间
     */
    @TableField(value = "deleted_time")
    private LocalDateTime deletedTime;

    /**
     * 删除人
     */
    @TableField(value = "deleter")
    private String deleter;

    @Version
    @TableField(value = "version")
    private Integer version;

}
