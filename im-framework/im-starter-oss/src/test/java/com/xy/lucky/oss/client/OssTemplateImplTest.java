package com.xy.lucky.oss.client;

import com.amazonaws.HttpMethod;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.amazonaws.services.s3.model.GetObjectRequest;
import com.amazonaws.services.s3.model.S3Object;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URL;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link OssTemplateImpl} 与 S3 SDK 交互的契约单测：桶公开策略只读、PUT 预签名可签入 Content-MD5、Range 读取走服务端区间。
 */
class OssTemplateImplTest {

    private AmazonS3 amazonS3;
    private OssTemplateImpl template;

    @BeforeEach
    void setUp() {
        amazonS3 = mock(AmazonS3.class);
        OssProperties properties = new OssProperties();
        properties.setPresignedUrlExpiry(3600);
        template = new OssTemplateImpl(amazonS3, properties);
    }

    @Test
    void setBucketPublicShouldOnlyGrantAnonymousRead() {
        ArgumentCaptor<String> policy = ArgumentCaptor.forClass(String.class);

        assertThat(template.setBucketPublic("2026-avatar")).isTrue();

        verify(amazonS3).setBucketPolicy(eq("2026-avatar"), policy.capture());
        assertThat(policy.getValue())
                .contains("s3:GetObject")
                .doesNotContain("s3:PutObject")
                .doesNotContain("s3:DeleteObject")
                .contains("arn:aws:s3:::2026-avatar/*");
    }

    @Test
    void presignedPutUrlShouldSignContentMd5AndContentTypeWhenProvided() throws Exception {
        when(amazonS3.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenReturn(new URL("http://minio/bucket/obj?sig"));
        ArgumentCaptor<GeneratePresignedUrlRequest> captor = ArgumentCaptor.forClass(GeneratePresignedUrlRequest.class);

        String url = template.getPresignedPutUrl("bucket", "obj", 900, "image/png", "1B2M2Y8AsgTpgAmY7PhCfg==");

        assertThat(url).isEqualTo("http://minio/bucket/obj?sig");
        verify(amazonS3).generatePresignedUrl(captor.capture());
        GeneratePresignedUrlRequest request = captor.getValue();
        assertThat(request.getMethod()).isEqualTo(HttpMethod.PUT);
        assertThat(request.getContentType()).isEqualTo("image/png");
        assertThat(request.getContentMd5()).isEqualTo("1B2M2Y8AsgTpgAmY7PhCfg==");
    }

    @Test
    void presignedPutUrlShouldNotSignHeadersWhenAbsent() throws Exception {
        when(amazonS3.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenReturn(new URL("http://minio/bucket/obj?sig"));
        ArgumentCaptor<GeneratePresignedUrlRequest> captor = ArgumentCaptor.forClass(GeneratePresignedUrlRequest.class);

        template.getPresignedPutUrl("bucket", "obj", 900);

        verify(amazonS3).generatePresignedUrl(captor.capture());
        assertThat(captor.getValue().getContentType()).isNull();
        assertThat(captor.getValue().getContentMd5()).isNull();
    }

    @Test
    void rangedGetObjectShouldUseServerSideRange() {
        when(amazonS3.getObject(any(GetObjectRequest.class))).thenReturn(new S3Object());
        ArgumentCaptor<GetObjectRequest> captor = ArgumentCaptor.forClass(GetObjectRequest.class);

        template.getObject("bucket", "obj", 10, 19);

        verify(amazonS3).getObject(captor.capture());
        assertThat(captor.getValue().getRange()).containsExactly(10L, 19L);
    }

    @Test
    void rangedGetObjectShouldRejectInvalidInterval() {
        assertThatThrownBy(() -> template.getObject("bucket", "obj", 5, 4))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
