package com.xy.lucky.oss.client;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * URL 解析器的策略:CDN 关/无域名/私有桶 → 预签名(现状);CDN 开 + 公开桶 → 稳定 CDN URL(不签名)。
 */
class DefaultObjectUrlResolverTest {

    private CdnProperties cdn(boolean enabled, String domain) {
        CdnProperties p = new CdnProperties();
        p.setEnabled(enabled);
        p.setDomain(domain);
        p.setDefaultPolicy("presigned");
        p.setBucketPolicy(Map.of("*-avatar", "public"));
        return p;
    }

    @Test
    void cdnDisabledFallsBackToPresigned() {
        OssTemplate oss = mock(OssTemplate.class);
        when(oss.getPresignedUrl(eq("2026-8-avatar"), eq("2026/08/01/x.png"), anyInt())).thenReturn("http://minio/a?sig");
        DefaultObjectUrlResolver r = new DefaultObjectUrlResolver(oss, cdn(false, "https://cdn.example.com"));

        assertThat(r.resolve("2026-8-avatar", "2026/08/01/x.png", 60)).isEqualTo("http://minio/a?sig");
        verify(oss).getPresignedUrl("2026-8-avatar", "2026/08/01/x.png", 60);
    }

    @Test
    void publicBucketReturnsStableCdnUrlWithoutPresign() {
        OssTemplate oss = mock(OssTemplate.class);
        DefaultObjectUrlResolver r = new DefaultObjectUrlResolver(oss, cdn(true, "https://cdn.example.com/"));

        assertThat(r.resolve("2026-8-avatar", "2026/08/01/x.png", 60))
                .isEqualTo("https://cdn.example.com/2026-8-avatar/2026/08/01/x.png");
        verifyNoInteractions(oss); // 公开桶不签名
    }

    @Test
    void privateBucketStaysPresignedEvenWhenCdnEnabled() {
        OssTemplate oss = mock(OssTemplate.class);
        when(oss.getPresignedUrl(eq("2026-8-image"), eq("k"), anyInt())).thenReturn("http://minio/img?sig");
        DefaultObjectUrlResolver r = new DefaultObjectUrlResolver(oss, cdn(true, "https://cdn.example.com"));

        assertThat(r.resolve("2026-8-image", "k", 60)).isEqualTo("http://minio/img?sig");
    }

    @Test
    void enabledButBlankDomainFallsBackToPresigned() {
        OssTemplate oss = mock(OssTemplate.class);
        when(oss.getPresignedUrl(eq("2026-8-avatar"), eq("k"), anyInt())).thenReturn("http://minio/x?sig");
        DefaultObjectUrlResolver r = new DefaultObjectUrlResolver(oss, cdn(true, ""));

        assertThat(r.resolve("2026-8-avatar", "k", 60)).isEqualTo("http://minio/x?sig");
    }

    @Test
    void wildcardMatching() {
        assertThat(DefaultObjectUrlResolver.matches("*", "anything")).isTrue();
        assertThat(DefaultObjectUrlResolver.matches("*-avatar", "2026-8-avatar")).isTrue();
        assertThat(DefaultObjectUrlResolver.matches("*-avatar", "2026-8-image")).isFalse();
        assertThat(DefaultObjectUrlResolver.matches("image*", "image-2026")).isTrue();
        assertThat(DefaultObjectUrlResolver.matches("*av*", "x-avatar-y")).isTrue();
        assertThat(DefaultObjectUrlResolver.matches("avatar", "2026-avatar-x")).isTrue();
    }
}
