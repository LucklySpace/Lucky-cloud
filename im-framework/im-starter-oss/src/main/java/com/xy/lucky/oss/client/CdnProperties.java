package com.xy.lucky.oss.client;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CDN 配置(前缀 {@code lucky.im.oss.cdn})。
 *
 * <p>默认<b>关</b>=完全保持预签名现状(零行为变化)。开启后按<b>桶策略</b>决定客户端 URL 怎么出:
 * <ul>
 *   <li>{@code public}:{@code https://{domain}/{bucket}/{key}} —— 稳定 URL、可长缓存、无签名,
 *       用于<b>公开桶</b>(如头像/贴纸,桶已 setBucketPublic,CDN 匿名回源);</li>
 *   <li>{@code presigned}(默认):保持 S3 预签名,不走 CDN(私有内容)。</li>
 * </ul>
 * (签名版 {@code signed}=CDN 边缘鉴权,本期未实现,配成 signed 会退回 presigned。)
 *
 * <p>内容寻址红利:objectKey 随机 + identifier 内容 md5 去重 → 同内容同 key、改内容必换 key,
 * 故 CDN 可 {@code Cache-Control: immutable} 永不失效,只删除才需 purge。
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.oss.cdn")
public class CdnProperties {

    /** 总开关。默认关。 */
    private boolean enabled = false;

    /** CDN 域名(建议 https,顺带规避 iOS ATS 明文限制),如 {@code https://cdn.example.com}。 */
    private String domain = "";

    /** 每桶策略:pattern(支持 {@code *} 前/后缀通配)→ {@code public} | {@code presigned}。 */
    private Map<String, String> bucketPolicy = new LinkedHashMap<>();

    /** 未命中 {@link #bucketPolicy} 时的默认策略。 */
    private String defaultPolicy = "presigned";
}
