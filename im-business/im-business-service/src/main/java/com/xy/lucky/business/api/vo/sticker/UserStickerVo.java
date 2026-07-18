package com.xy.lucky.business.api.vo.sticker;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 用户收藏表情 VO。 */
@Data
@Accessors(chain = true)
@Schema(description = "用户收藏表情")
public class UserStickerVo {

    @Schema(description = "收藏ID")
    private String id;

    @Schema(description = "表情名称")
    private String name;

    @Schema(description = "访问URL")
    private String url;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "收藏时间")
    private LocalDateTime createTime;
}
