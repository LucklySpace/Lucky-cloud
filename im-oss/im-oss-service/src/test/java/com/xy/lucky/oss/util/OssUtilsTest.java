package com.xy.lucky.oss.util;

import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.client.OssTemplate;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 分片初始化对象键/桶生成的安全性单元测试。
 * <p>
 * 关键不变量：对象键必须由服务端随机 token 生成，绝不能包含客户端文件名（防路径穿越/可预测键）；
 * 桶必须依据校验后的类型编码选择，而非客户端文件名后缀。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OssUtilsTest {

    private static final String MALICIOUS_FILE_NAME = "../../evil.html";
    private static final String TOKEN = "OBJTOKEN123";

    @Mock
    private OssTemplate ossTemplate;
    @Mock
    private OssProperties ossProperties;
    @Mock
    private ImBizIdDubboService bizIdService;

    private OssUtils ossUtils;

    @BeforeEach
    void setUp() {
        ossUtils = new OssUtils();
        ReflectionTestUtils.setField(ossUtils, "ossTemplate", ossTemplate);
        ReflectionTestUtils.setField(ossUtils, "ossProperties", ossProperties);
        ReflectionTestUtils.setField(ossUtils, "bizIdService", bizIdService);

        lenient().when(bizIdService.nextOssObjectNameToken()).thenReturn(TOKEN);
        lenient().when(bizIdService.nextOssUploadId()).thenReturn("UPLOAD1");
        lenient().when(ossTemplate.bucketExists(anyString())).thenReturn(true);
        lenient().when(ossProperties.getPresignedUrlExpiry()).thenReturn(3600);
        lenient().when(ossTemplate.getPresignedPutUrl(anyString(), anyString(), anyInt())).thenReturn("http://put");
        lenient().when(ossTemplate.initiateMultipartUpload(anyString(), anyString(), anyString())).thenReturn("MPU1");
        lenient().when(ossTemplate.getPresignedUploadPartUrl(anyString(), anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn("http://part");
    }

    @Test
    void initUploadUsesRandomObjectKeyAndCodeBucketNotClientFileName() {
        OssFilePo req = OssFilePo.builder()
                .identifier("md5")
                .fileName(MALICIOUS_FILE_NAME)
                .fileType("document")
                .suffix("pdf")
                .partNum(1)
                .build();

        ossUtils.initUpload(req);

        assertServerControlledKeyAndBucket(req);
    }

    @Test
    void initMultiPartUploadUsesRandomObjectKeyAndCodeBucketNotClientFileName() {
        OssFilePo req = OssFilePo.builder()
                .identifier("md5")
                .fileName(MALICIOUS_FILE_NAME)
                .fileType("document")
                .suffix("pdf")
                .contentType("application/pdf")
                .partNum(3)
                .build();

        ossUtils.initMultiPartUpload(req);

        assertServerControlledKeyAndBucket(req);
    }

    private void assertServerControlledKeyAndBucket(OssFilePo req) {
        String datePath = LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        String expectedYearBucket = LocalDate.now().getYear() + "-document";

        assertThat(req.getObjectKey())
                .as("对象键必须为 服务端随机token + 校验后后缀，且不含客户端文件名/路径穿越")
                .isEqualTo(datePath + "/" + TOKEN + ".pdf")
                .doesNotContain("..")
                .doesNotContain("evil")
                .doesNotContain(".html");

        assertThat(req.getBucketName())
                .as("桶必须依据校验后的类型编码选择，而非客户端文件名后缀")
                .isEqualTo(expectedYearBucket);
    }
}
