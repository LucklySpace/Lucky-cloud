package com.xy.lucky.system.function.media.dto;

/**
 * 媒体上传结果。
 * <p>
 * {@code path}/{@code url} 均为对象的可访问地址（前端 uploadImageFile 读取 path??url），
 * 另附 {@code bucket}/{@code objectKey} 便于后续按需重建地址或删除。
 */
public record MediaUploadVo(
        String path,
        String url,
        String bucket,
        String objectKey
) {
}
