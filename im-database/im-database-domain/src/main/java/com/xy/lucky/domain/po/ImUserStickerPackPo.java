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
 * 用户收藏（订阅）的平台表情包（im_user_sticker_pack）。
 * <p>
 * 用户↔表情包 多对多引用：用户从平台众多表情包里挑选若干加入个人面板。仅存关联，不复制包内表情；
 * 展示时按 packId 回查 {@link StickerPackPo}。与「收藏单张图」{@link ImUserStickerPo} 是两条独立的链路。
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_user_sticker_pack")
@Schema(description = "用户收藏的表情包")
public class ImUserStickerPackPo implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    /** 归属用户 */
    @TableField("user_id")
    private Long userId;

    /** 收藏的表情包 ID */
    @TableField("pack_id")
    private String packId;

    /** 排序（越小越靠前，新增取当前最大值+1） */
    @TableField("sort")
    private Integer sort;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
