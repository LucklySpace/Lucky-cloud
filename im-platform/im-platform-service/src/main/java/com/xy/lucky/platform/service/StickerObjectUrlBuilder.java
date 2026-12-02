package com.xy.lucky.platform.service;

import com.xy.lucky.oss.client.CdnProperties;
import com.xy.lucky.oss.client.OssProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Optional;

/**
 * 表情对象<b>稳定 URL</b> 生成器（落库用）。
 *
 * <p>贴纸桶是公开桶（匿名可读），落库的 URL 必须是<b>不带签名的稳定地址</b>：预签名 URL 24h 即失效，
 * 而 URL 会内嵌进消息体、被使用端 Redis 快照缓存、被客户端媒体缓存按 URL 建 key，一旦过期整条链路全废。
 * PO 同时保留 bucket/objectKey，日后若切私有桶可据此重签，不依赖 url 列。
 *
 * <p>拼法与 im-starter-oss {@code DefaultObjectUrlResolver}/{@code OssTemplateImpl} 一致：
 * <ul>
 *   <li>CDN 开启且配置域名：{@code https://{cdn}/{bucket}/{key}}；</li>
 *   <li>否则 path-style：{@code {endpoint}/{bucket}/{key}}；virtual-host：{@code {scheme}://{bucket}.{host}/{key}}。</li>
 * </ul>
 * endpoint 取顶层配置，未配则取 defaultProvider 的 endpoint（im-platform 走多 provider 配置）。
 */
@Component
@RequiredArgsConstructor
public class StickerObjectUrlBuilder {

    private final OssProperties ossProperties;
    private final CdnProperties cdnProperties;

    public String stableUrl(String bucket, String objectKey) {
        String key = objectKey != null && objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        if (cdnProperties.isEnabled() && StringUtils.hasText(cdnProperties.getDomain())) {
            return stripTrailingSlash(cdnProperties.getDomain()) + "/" + bucket + "/" + key;
        }
        String endpoint = stripTrailingSlash(resolveEndpoint());
        if (resolvePathStyle()) {
            return endpoint + "/" + bucket + "/" + key;
        }
        URI uri = URI.create(endpoint);
        String scheme = uri.getScheme() == null ? "http" : uri.getScheme();
        String host = uri.getHost() == null ? endpoint : uri.getHost();
        String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        return scheme + "://" + bucket + "." + host + port + "/" + key;
    }

    private String resolveEndpoint() {
        if (StringUtils.hasText(ossProperties.getEndpoint())) {
            return ossProperties.getEndpoint();
        }
        return Optional.ofNullable(defaultProvider())
                .map(OssProperties.Provider::getEndpoint)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .orElseThrow(() -> new IllegalStateException("OSS endpoint 未配置，无法生成表情稳定 URL"));
    }

    private boolean resolvePathStyle() {
        if (StringUtils.hasText(ossProperties.getEndpoint())) {
            return Boolean.TRUE.equals(ossProperties.getPathStyleAccess());
        }
        return Optional.ofNullable(defaultProvider())
                .map(OssProperties.Provider::getPathStyleAccess)
                .map(Boolean.TRUE::equals)
                .orElse(false);
    }

    private OssProperties.Provider defaultProvider() {
        if (ossProperties.getProviders() == null || !StringUtils.hasText(ossProperties.getDefaultProvider())) {
            return null;
        }
        return ossProperties.getProviders().get(ossProperties.getDefaultProvider());
    }

    private static String stripTrailingSlash(String s) {
        return s.replaceAll("/+$", "");
    }
}
