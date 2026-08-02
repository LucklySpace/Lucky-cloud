package com.xy.lucky.oss.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 默认 URL 解析器:CDN 关或桶非 public → 预签名(经 {@link OssTemplate} 按桶路由);
 * CDN 开且桶命中 {@code public} 策略 → 稳定 CDN 公开 URL({@code https://{domain}/{bucket}/{key}})。
 *
 * <p>MinIO 走 path-style,回源路径即 {@code /bucket/key},故 CDN URL 直接镜像该路径。签名策略本期未实现,
 * 命中 {@code signed} 时退回预签名(不阻断)。
 */
@Slf4j
public class DefaultObjectUrlResolver implements ObjectUrlResolver {

    static final String POLICY_PUBLIC = "public";

    private final OssTemplate ossTemplate;
    private final CdnProperties cdn;

    public DefaultObjectUrlResolver(OssTemplate ossTemplate, CdnProperties cdn) {
        this.ossTemplate = ossTemplate;
        this.cdn = cdn;
    }

    @Override
    public String resolve(String bucket, String objectKey, int expiry) {
        if (cdn.isEnabled() && StringUtils.hasText(cdn.getDomain())
                && POLICY_PUBLIC.equalsIgnoreCase(policyFor(bucket))) {
            return cdnPublicUrl(bucket, objectKey);
        }
        // 现状:预签名(DelegatingOssTemplate 按桶后缀路由到对应 provider)
        return ossTemplate.getPresignedUrl(bucket, objectKey, expiry);
    }

    private String cdnPublicUrl(String bucket, String objectKey) {
        String domain = cdn.getDomain().replaceAll("/+$", "");
        String key = objectKey != null && objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        return domain + "/" + bucket + "/" + key;
    }

    /** 桶 → 策略(命中 bucketPolicy 的第一条;否则 defaultPolicy)。 */
    String policyFor(String bucket) {
        if (bucket != null && cdn.getBucketPolicy() != null) {
            for (Map.Entry<String, String> e : cdn.getBucketPolicy().entrySet()) {
                if (matches(e.getKey(), bucket)) {
                    return e.getValue();
                }
            }
        }
        return cdn.getDefaultPolicy();
    }

    /** 简单通配:{@code *} 全匹配、{@code *x} 后缀、{@code x*} 前缀、{@code *x*} 包含、否则相等/包含。 */
    static boolean matches(String pattern, String bucket) {
        if (pattern == null || bucket == null) {
            return false;
        }
        if (pattern.equals("*") || pattern.equalsIgnoreCase(bucket)) {
            return true;
        }
        boolean pre = pattern.startsWith("*");
        boolean suf = pattern.endsWith("*");
        if (pre && suf) {
            return bucket.contains(pattern.substring(1, pattern.length() - 1));
        }
        if (pre) {
            return bucket.endsWith(pattern.substring(1));
        }
        if (suf) {
            return bucket.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        return bucket.contains(pattern);
    }
}
