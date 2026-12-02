package com.xy.lucky.oss.review;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * X-File-Name 头值安全性：中文/空格等非 ASCII 文件名必须能被 JDK HttpClient 接受（此前直接设置会抛 IAE 导致整张图审核失败）。
 */
class NsfwImageContentReviewServiceTest {

    private static final URI ENDPOINT = URI.create("http://localhost:3333/classify");

    @Test
    void chineseFilenameIsPercentEncodedAndAcceptedAsHeaderValue() {
        String raw = "测试 图片.png";

        // 对照：原始值会被 JDK HttpClient 拒绝
        assertThatThrownBy(() -> HttpRequest.newBuilder(ENDPOINT).header("X-File-Name", raw))
                .isInstanceOf(IllegalArgumentException.class);

        String encoded = NsfwImageContentReviewService.headerSafeFilename(raw);
        assertThatCode(() -> HttpRequest.newBuilder(ENDPOINT).header("X-File-Name", encoded))
                .doesNotThrowAnyException();
        assertThat(encoded).isNotEqualTo(raw).matches("[\\x21-\\x7E]+");
        // 接收端按 UTF-8 解码可还原
        assertThat(URLDecoder.decode(encoded, StandardCharsets.UTF_8)).isEqualTo(raw);
    }

    @Test
    void blankFilenameFallsBackToPlaceholder() {
        assertThat(NsfwImageContentReviewService.headerSafeFilename(null)).isEqualTo("image");
        assertThat(NsfwImageContentReviewService.headerSafeFilename("  ")).isEqualTo("image");
    }
}
