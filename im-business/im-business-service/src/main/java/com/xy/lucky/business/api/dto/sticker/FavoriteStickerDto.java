package com.xy.lucky.business.api.dto.sticker;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 收藏表情请求：把用户自己的一张图片（客户端已经 im-oss 落存）登记为个人收藏。
 * <p>
 * 「图片上传」= 客户端先上传拿到 url 再登记；「图片转储」= 把消息里已有图片的 url 直接登记。二者对本接口一致。
 * 收藏是<b>用户个人</b>范畴，与平台「表情包/包内表情」互不相干——不支持收藏包内表情。
 */
@Data
@Schema(description = "收藏表情请求")
public class FavoriteStickerDto implements Serializable {

    @NotNull(message = "userId 不能为空")
    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @NotBlank(message = "图片URL不能为空")
    @Schema(description = "图片URL", requiredMode = Schema.RequiredMode.REQUIRED)
    private String url;

    @Schema(description = "表情名称")
    private String name;

    @Schema(description = "对象所在桶")
    private String bucket;

    @Schema(description = "对象Key")
    private String objectKey;

    @Schema(description = "内容类型")
    private String contentType;

    @Schema(description = "文件大小（字节）")
    private Long fileSize;
}
