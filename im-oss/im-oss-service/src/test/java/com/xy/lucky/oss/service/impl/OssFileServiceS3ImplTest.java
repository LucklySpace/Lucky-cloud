package com.xy.lucky.oss.service.impl;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.domain.mapper.FileVoMapper;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.util.FileTypeDetector;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OssFileServiceS3ImplTest {

    private static final int SNIFF_BYTES = 64 * 1024;
    private static final String IDENTIFIER = "md5";
    private static final String BUCKET = "2026-image";
    private static final String OBJECT = "2026/07/18/OBJTOKEN.gif";

    @Mock
    private OssUtils ossUtils;
    @Mock
    private RedisUtils redisUtils;
    @Mock
    private OssFileRepository ossFileRepository;
    @Mock
    private FileTypeDetector fileTypeDetector;
    @Mock
    private FileVoMapper fileVoMapper;

    private OssFileServiceS3Impl service;

    @BeforeEach
    void setUp() {
        service = new OssFileServiceS3Impl();
        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
        ReflectionTestUtils.setField(service, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(service, "ossFileRepository", ossFileRepository);
        ReflectionTestUtils.setField(service, "fileTypeDetector", fileTypeDetector);
        ReflectionTestUtils.setField(service, "fileVoMapper", fileVoMapper);
    }

    @Test
    void cleanupExpiredMultipartUploadsShouldAbortAndDeleteMetadata() {
        OssFilePo expired = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .bucketName("bucket")
                .objectKey("object")
                .uploadId("upload")
                .isFinish(BoolEnum.NO)
                .createTime(LocalDateTime.now().minusHours(1))
                .build();

        when(redisUtils.setIfAbsent(eq("im:oss:multipart:cleanup:lock"), eq("1"), eq(55L))).thenReturn(true);
        when(ossFileRepository.findTop200ByIsFinishAndCreateTimeBeforeOrderByCreateTimeAsc(eq(BoolEnum.NO), any()))
                .thenReturn(List.of(expired));

        service.cleanupExpiredMultipartUploads();

        verify(ossUtils).abortMultipartUpload(expired);
        verify(redisUtils).del("im:oss:file:md5");
        verify(ossFileRepository).deleteByIdentifier(IDENTIFIER);
        verify(redisUtils).del("im:oss:multipart:cleanup:lock");
    }

    @Test
    void initMultiPartUploadShouldRejectNonWhitelistedDeclaredTypeBeforeCreatingObject() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("evil.html")
                .contentType("text/html")
                .partNum(2)
                .build();

        when(redisUtils.setIfAbsent(eq("im:oss:upload:lock:md5"), eq("1"), eq(60L))).thenReturn(true);
        when(fileTypeDetector.resolveDeclaredMimeType("text/html", "evil.html")).thenReturn("text/html");
        doThrow(new FileException(ResultCode.FILE_OPERATION_FAILED, "文件不支持该文件类型"))
                .when(fileTypeDetector).validateByScene(eq("text/html"), eq(FileTypeDetector.UploadScene.FILE));

        assertThatThrownBy(() -> service.initMultiPartUpload(req)).isInstanceOf(FileException.class);

        verify(ossUtils, never()).initUpload(any());
        verify(ossUtils, never()).initMultiPartUpload(any());
        verify(redisUtils).del("im:oss:upload:lock:md5");
    }

    @Test
    void mergeShouldRejectAndDeleteObjectWhenRealContentNotWhitelisted() {
        OssFilePo po = pendingUpload();
        when(redisUtils.get("im:oss:file:md5")).thenReturn(po);
        when(ossUtils.mergeOssFileUpload(po)).thenReturn("http://presigned");
        when(ossUtils.readObjectHead(eq(BUCKET), eq(OBJECT), eq(SNIFF_BYTES)))
                .thenReturn(new byte[]{'<', 'h', 't', 'm', 'l', '>'});
        when(fileTypeDetector.detect(any(byte[].class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("text/html", "html", "document"));
        doThrow(new FileException(ResultCode.FILE_OPERATION_FAILED, "文件不支持该文件类型"))
                .when(fileTypeDetector)
                .validateByScene(any(FileTypeDetector.DetectedFileType.class), eq(FileTypeDetector.UploadScene.FILE));

        assertThatThrownBy(() -> service.mergeMultipartUpload(IDENTIFIER)).isInstanceOf(FileException.class);

        verify(ossUtils).deleteObjectQuietly(BUCKET, OBJECT);
        verify(ossFileRepository).deleteByIdentifier(IDENTIFIER);
        verify(ossUtils, never()).setObjectContentType(anyString(), anyString(), anyString());
    }

    @Test
    void mergeShouldPinDetectedContentTypeWhenRealContentWhitelisted() {
        OssFilePo po = pendingUpload();
        when(redisUtils.get("im:oss:file:md5")).thenReturn(po);
        when(ossUtils.mergeOssFileUpload(po)).thenReturn("http://presigned");
        when(ossUtils.readObjectHead(eq(BUCKET), eq(OBJECT), eq(SNIFF_BYTES)))
                .thenReturn(new byte[]{'G', 'I', 'F', '8', '9', 'a'});
        when(fileTypeDetector.detect(any(byte[].class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("image/gif", "gif", "image"));
        when(fileVoMapper.toVo(po)).thenReturn(new FileVo());

        FileVo vo = service.mergeMultipartUpload(IDENTIFIER);

        verify(ossUtils).setObjectContentType(BUCKET, OBJECT, "image/gif");
        verify(ossUtils, never()).deleteObjectQuietly(anyString(), anyString());
        assertThat(vo.getPath()).isEqualTo("http://presigned");
        assertThat(po.getContentType()).isEqualTo("image/gif");
        assertThat(po.getIsFinish()).isEqualTo(BoolEnum.YES);
    }

    private OssFilePo pendingUpload() {
        return OssFilePo.builder()
                .identifier(IDENTIFIER)
                .bucketName(BUCKET)
                .objectKey(OBJECT)
                .uploadId("UPLOAD1")
                .partNum(2)
                .isFinish(BoolEnum.NO)
                .createTime(LocalDateTime.now())
                .build();
    }
}
