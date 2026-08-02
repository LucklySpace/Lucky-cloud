package com.xy.lucky.oss.client;

/**
 * 客户端对象访问 URL 解析器 —— 「预签名 ↔ CDN」的可选切换接缝。
 *
 * <p>im-oss 所有出给客户端的 {@code FileVo.path}/{@code thumbnailPath} 都经此产生:默认(CDN 关或桶非
 * public)返回<b>预签名 URL</b>(现状);CDN 开启且桶命中 {@code public} 策略,返回<b>稳定 CDN URL</b>。
 * 默认实现 {@link DefaultObjectUrlResolver};以 SPI 形式暴露,便于将来接 CDN 边缘签名等实现。
 */
public interface ObjectUrlResolver {

    /**
     * @param bucket    桶名
     * @param objectKey 对象键(含日期前缀,如 {@code 2026/08/01/xxx.png})
     * @param expiry    预签名有效期(秒);CDN 公开 URL 忽略此参数
     * @return 客户端可访问的 URL
     */
    String resolve(String bucket, String objectKey, int expiry);
}
