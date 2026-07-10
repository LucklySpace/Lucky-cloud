package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 表情包（im_sticker_pack）。原 im-platform JPA 实体迁入 im-database，改为 MyBatis-Plus。
 * 不继承 BasePo：原表无 shard_key/creator 等分片审计列，独立声明时间字段以保持表结构不变。
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_sticker_pack")
@Schema(description = "表情包")
public class StickerPackPo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键")
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    @Schema(description = "包编码（唯一）")
    @TableField("code")
    private String code;

    @Schema(description = "包名称")
    @TableField("name")
    private String name;

    @Schema(description = "描述")
    @TableField("description")
    private String description;

    @Schema(description = "封面所在桶")
    @TableField("bucket")
    private String bucket;

    @Schema(description = "封面对象 Key")
    @TableField("object_key")
    private String objectKey;

    @Schema(description = "封面外网 URL")
    @TableField("url")
    private String url;

    @Schema(description = "是否启用")
    @TableField("enabled")
    private Boolean enabled;

    @Schema(description = "热度")
    @TableField("heat")
    private Long heat;

    @Schema(description = "创建时间")
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
