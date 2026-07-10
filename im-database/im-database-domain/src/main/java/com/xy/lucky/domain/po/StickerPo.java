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
 * 表情条目（im_sticker）。原 im-platform JPA 实体迁入 im-database，改为 MyBatis-Plus。
 * 原 JPA @ManyToOne pack 关联扁平化为 packId 字段（Dubbo 传输要求扁平 PO）。
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_sticker")
@Schema(description = "表情条目")
public class StickerPo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键")
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    @Schema(description = "所属表情包 ID")
    @TableField("pack_id")
    private String packId;

    @Schema(description = "表情名称")
    @TableField("name")
    private String name;

    @Schema(description = "标签（逗号分隔）")
    @TableField("tags")
    private String tags;

    @Schema(description = "所在桶")
    @TableField("bucket")
    private String bucket;

    @Schema(description = "对象 Key")
    @TableField("object_key")
    private String objectKey;

    @Schema(description = "外网 URL")
    @TableField("url")
    private String url;

    @Schema(description = "排序")
    @TableField("sort")
    private Integer sort;

    @Schema(description = "内容类型")
    @TableField("content_type")
    private String contentType;

    @Schema(description = "文件大小（字节）")
    @TableField("file_size")
    private Long fileSize;

    @Schema(description = "创建时间")
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
