package com.xy.lucky.platform.service;

import com.xy.lucky.oss.client.CdnProperties;
import com.xy.lucky.oss.client.OssProperties;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 表情落库 URL 必须是不带签名的稳定地址（预签名 24h 过期会让消息内嵌 url/缓存整体失效）。
 */
class StickerObjectUrlBuilderTest {

    private static OssProperties providerProps(String endpoint, boolean pathStyle) {
        OssProperties props = new OssProperties();
        OssProperties.Provider p = new OssProperties.Provider();
        p.setEndpoint(endpoint);
        p.setPathStyleAccess(pathStyle);
        props.setProviders(Map.of("default", p));
        props.setDefaultProvider("default");
        return props;
    }

    @Test
    void pathStyleShouldJoinEndpointBucketKeyWithoutSignature() {
        StickerObjectUrlBuilder builder = new StickerObjectUrlBuilder(providerProps("http://127.0.0.1:9000/", true), new CdnProperties());

        String url = builder.stableUrl("box-im", "sticker/p1/a.png");

        assertThat(url).isEqualTo("http://127.0.0.1:9000/box-im/sticker/p1/a.png").doesNotContain("?");
    }

    @Test
    void virtualHostStyleShouldPrefixBucketToHost() {
        StickerObjectUrlBuilder builder = new StickerObjectUrlBuilder(providerProps("https://s3.example.com", false), new CdnProperties());

        assertThat(builder.stableUrl("box-im", "/sticker/p1/a.png")).isEqualTo("https://box-im.s3.example.com/sticker/p1/a.png");
    }

    @Test
    void cdnEnabledShouldUseCdnDomain() {
        CdnProperties cdn = new CdnProperties();
        cdn.setEnabled(true);
        cdn.setDomain("https://cdn.example.com/");
        StickerObjectUrlBuilder builder = new StickerObjectUrlBuilder(providerProps("http://127.0.0.1:9000", true), cdn);

        assertThat(builder.stableUrl("box-im", "sticker/p1/a.png")).isEqualTo("https://cdn.example.com/box-im/sticker/p1/a.png");
    }

    @Test
    void topLevelEndpointShouldWinOverProvider() {
        OssProperties props = providerProps("http://provider:9000", true);
        props.setEndpoint("http://top:9000");
        props.setPathStyleAccess(true);

        assertThat(new StickerObjectUrlBuilder(props, new CdnProperties()).stableUrl("b", "k")).isEqualTo("http://top:9000/b/k");
    }

    @Test
    void missingEndpointShouldFailFast() {
        assertThatThrownBy(() -> new StickerObjectUrlBuilder(new OssProperties(), new CdnProperties()).stableUrl("b", "k"))
                .isInstanceOf(IllegalStateException.class);
    }
}
