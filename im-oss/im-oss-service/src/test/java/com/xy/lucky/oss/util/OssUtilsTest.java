package com.xy.lucky.oss.util;

import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.client.OssTemplate;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
    private static final int PUT_EXPIRY = 900;
    /** md5("") 的 hex 与其 base64（S3 Content-MD5 形式）。 */
    private static final String EMPTY_MD5_HEX = "d41d8cd98f00b204e9800998ecf8427e";
    private static final String EMPTY_MD5_B64 = "1B2M2Y8AsgTpgAmY7PhCfg==";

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
        lenient().when(ossProperties.getPresignedPutExpiry()).thenReturn(PUT_EXPIRY);
        lenient().when(ossProperties.getSignPutContentMd5()).thenReturn(false);
        lenient().when(ossTemplate.getPresignedPutUrl(anyString(), anyString(), anyInt())).thenReturn("http://put");
        lenient().when(ossTemplate.getPresignedPutUrl(anyString(), anyString(), anyInt(), any(), any())).thenReturn("http://put");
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

    // ---------- PUT 预签名：短 TTL + 可选 Content-MD5 ----------

    @Test
    void initUploadUsesShortPutExpiryAndSkipsContentMd5ByDefault() {
        OssFilePo req = singleReq(EMPTY_MD5_HEX);

        ossUtils.initUpload(req);

        // 单片 PUT 走独立的短 TTL（而非 7 天 GET 过期）；开关默认关：不签 Content-MD5 / Content-Type
        verify(ossTemplate).getPresignedPutUrl(eq(req.getBucketName()), eq(req.getObjectKey()), eq(PUT_EXPIRY), isNull(), isNull());
        verify(ossTemplate, never()).getPresignedPutUrl(anyString(), anyString(), eq(3600), any(), any());
    }

    @Test
    void initUploadSignsContentMd5FromIdentifierWhenEnabled() {
        when(ossProperties.getSignPutContentMd5()).thenReturn(true);
        OssFilePo req = singleReq(EMPTY_MD5_HEX);

        ossUtils.initUpload(req);

        verify(ossTemplate).getPresignedPutUrl(eq(req.getBucketName()), eq(req.getObjectKey()), eq(PUT_EXPIRY), isNull(), eq(EMPTY_MD5_B64));
    }

    @Test
    void initUploadDoesNotSignContentMd5WhenIdentifierIsNotMd5Hex() {
        when(ossProperties.getSignPutContentMd5()).thenReturn(true);
        OssFilePo req = singleReq("not-a-md5");

        ossUtils.initUpload(req);

        verify(ossTemplate).getPresignedPutUrl(anyString(), anyString(), eq(PUT_EXPIRY), isNull(), isNull());
    }

    @Test
    void initMultiPartUploadUsesShortPutExpiryForPartUrls() {
        OssFilePo req = OssFilePo.builder().identifier("md5").fileName("a.pdf").fileType("document")
                .suffix("pdf").contentType("application/pdf").partNum(2).build();

        ossUtils.initMultiPartUpload(req);

        verify(ossTemplate, times(2)).getPresignedUploadPartUrl(anyString(), anyString(), eq("MPU1"), anyInt(), eq(PUT_EXPIRY));
    }

    @Test
    void md5HexToBase64ConvertsValidAndRejectsInvalid() {
        assertThat(OssUtils.md5HexToBase64(EMPTY_MD5_HEX)).isEqualTo(EMPTY_MD5_B64);
        assertThat(OssUtils.md5HexToBase64(null)).isNull();
        assertThat(OssUtils.md5HexToBase64("abc")).isNull();
        assertThat(OssUtils.md5HexToBase64("zz1d8cd98f00b204e9800998ecf8427e")).isNull();
    }

    // ---------- 合并：大小校验 + 业务异常透传 ----------

    @Test
    void mergeShouldDeleteObjectAndFailWhenActualSizeMismatchesDeclared() throws Exception {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").uploadId("u").partNum(1).fileSize(100L).build();
        when(ossTemplate.doesObjectExist("b", "o")).thenReturn(true);
        when(ossTemplate.getObjectMetadata("b", "o")).thenReturn(metadataOfSize(99));

        assertThatThrownBy(() -> ossUtils.mergeOssFileUpload(req))
                .isInstanceOf(FileException.class)
                .satisfies(e -> assertThat(((FileException) e).getCode()).isEqualTo(ResultCode.FILE_OPERATION_FAILED.getCode()));
        verify(ossTemplate).deleteObject("b", "o");
    }

    @Test
    void mergeShouldPassWhenActualSizeMatchesDeclared() throws Exception {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").uploadId("u").partNum(1).fileSize(100L).build();
        when(ossTemplate.doesObjectExist("b", "o")).thenReturn(true);
        when(ossTemplate.getObjectMetadata("b", "o")).thenReturn(metadataOfSize(100));
        when(ossTemplate.getPresignedUrl("b", "o", 3600)).thenReturn("http://get");

        assertThat(ossUtils.mergeOssFileUpload(req)).isEqualTo("http://get");
        verify(ossTemplate, never()).deleteObject(anyString(), anyString());
    }

    @Test
    void mergeShouldPropagateNotCompletedInsteadOfFoldingIntoOperationFailed() {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").uploadId("u").partNum(1).fileSize(100L).build();
        when(ossTemplate.doesObjectExist("b", "o")).thenReturn(false);

        assertThatThrownBy(() -> ossUtils.mergeOssFileUpload(req))
                .isInstanceOf(FileException.class)
                .satisfies(e -> assertThat(((FileException) e).getCode()).isEqualTo(ResultCode.FILE_NOT_COMPLETED.getCode()));
    }

    // ---------- 中止：单片分支删除已 PUT 对象 ----------

    @Test
    void abortSinglePartUploadDeletesAlreadyPutObject() throws Exception {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").partNum(1).build();

        ossUtils.abortMultipartUpload(req);

        verify(ossTemplate).deleteObject("b", "o");
        verify(ossTemplate, never()).abortMultipartUpload(anyString(), anyString(), anyString());
    }

    @Test
    void abortMultiPartUploadAbortsSession() {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").uploadId("u").partNum(3).build();

        ossUtils.abortMultipartUpload(req);

        verify(ossTemplate).abortMultipartUpload("b", "o", "u");
    }

    // ---------- 下载：服务端 Range ----------

    @Test
    void downloadWithRangeUsesServerSideRangeAndPartialContent() throws Exception {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").fileName("f.bin").build();
        when(ossTemplate.getObjectMetadata("b", "o")).thenReturn(metadataOfSize(100));
        when(ossTemplate.getObject("b", "o", 90L, 99L)).thenReturn(objectWithBytes(new byte[10]));

        ResponseEntity<?> resp = ossUtils.download(req, "bytes=-10");

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.PARTIAL_CONTENT);
        assertThat(resp.getHeaders().getFirst(HttpHeaders.CONTENT_RANGE)).isEqualTo("bytes 90-99/100");
        assertThat(resp.getHeaders().getContentLength()).isEqualTo(10L);
        assertThat(((InputStreamResource) resp.getBody()).getInputStream().readAllBytes()).hasSize(10);
        verify(ossTemplate, never()).getObject("b", "o");
    }

    @Test
    void downloadWithoutRangeReturnsWholeObject() {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").fileName("f.bin").build();
        when(ossTemplate.getObjectMetadata("b", "o")).thenReturn(metadataOfSize(5));
        when(ossTemplate.getObject("b", "o")).thenReturn(objectWithBytes(new byte[5]));

        ResponseEntity<?> resp = ossUtils.download(req, null);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getHeaders().getContentLength()).isEqualTo(5L);
        assertThat(resp.getHeaders().getFirst(HttpHeaders.CONTENT_RANGE)).isNull();
    }

    @Test
    void downloadWithUnsatisfiableRangeReturns416WithoutReadingObject() {
        OssFilePo req = OssFilePo.builder().bucketName("b").objectKey("o").fileName("f.bin").build();
        when(ossTemplate.getObjectMetadata("b", "o")).thenReturn(metadataOfSize(100));

        ResponseEntity<?> resp = ossUtils.download(req, "bytes=100-200");

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE);
        verify(ossTemplate, never()).getObject(anyString(), anyString(), anyLong(), anyLong());
        verify(ossTemplate, never()).getObject(anyString(), anyString());
    }

    private OssFilePo singleReq(String identifier) {
        return OssFilePo.builder().identifier(identifier).fileName("a.pdf").fileType("document").suffix("pdf").partNum(1).build();
    }

    private static ObjectMetadata metadataOfSize(long size) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(size);
        metadata.setContentType("application/octet-stream");
        return metadata;
    }

    private static S3Object objectWithBytes(byte[] bytes) {
        S3Object s3Object = new S3Object();
        s3Object.setObjectContent(new ByteArrayInputStream(bytes));
        return s3Object;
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
