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

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户收藏表情（im_user_sticker）。
 * <p>
 * 用户把「上传的图片」或「消息里转储的图片」收藏为个人表情；对象已由客户端经 im-oss 落存，这里只登记引用。
 * 与 {@link StickerPo}（表情包内条目）区别：本表以 userId 归属，不属于任何表情包。
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_user_sticker")
@Schema(description = "用户收藏表情")
public class ImUserStickerPo implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    /** 归属用户 */
    @TableField("user_id")
    private Long userId;

    /** 表情名称（可选，缺省用原文件名或“收藏N”） */
    @TableField("name")
    private String name;

    @TableField("bucket")
    private String bucket;

    @TableField("object_key")
    private String objectKey;

    /** 可访问 URL（必填） */
    @TableField("url")
    private String url;

    @TableField("content_type")
    private String contentType;

    @TableField("file_size")
    private Long fileSize;

    /** 排序（越小越靠前，新增取当前最大值+1） */
    @TableField("sort")
    private Integer sort;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
