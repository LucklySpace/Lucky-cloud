package com.xy.lucky.system.function.media.dto;

/** 一次对象存储写入的结果：桶 / 对象键 / 可访问 URL / 内容类型 / 字节数。 */
public record StoredObject(
        String bucket,
        String objectKey,
        String url,
        String contentType,
        long size
) {
}
