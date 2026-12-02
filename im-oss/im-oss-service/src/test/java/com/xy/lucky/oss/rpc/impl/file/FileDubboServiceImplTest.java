package com.xy.lucky.oss.rpc.impl.file;

import com.xy.lucky.oss.service.OssFileService;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.rpc.api.oss.dto.FileDownloadRangeDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Dubbo 文件服务：下载真正回填区间字节并释放流；上传签名必须签 PUT 而非 GET。
 */
@ExtendWith(MockitoExtension.class)
class FileDubboServiceImplTest {

    @Mock
    private OssFileService ossFileService;
    @Mock
    private OssUtils ossUtils;

    private FileDubboServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FileDubboServiceImpl();
        ReflectionTestUtils.setField(service, "ossFileService", ossFileService);
        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
    }

    @Test
    void downloadFileFillsRangeBytesFromContentRangeAndClosesStream() {
        byte[] payload = {1, 2, 3, 4, 5};
        AtomicBoolean closed = new AtomicBoolean(false);
        InputStream body = new ByteArrayInputStream(payload) {
            @Override
            public void close() {
                closed.set(true);
            }
        };
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_RANGE, "bytes 10-14/100");
        headers.set(HttpHeaders.CONTENT_TYPE, "application/pdf");
        doReturn(ResponseEntity.status(HttpStatus.PARTIAL_CONTENT).headers(headers).body(new InputStreamResource(body)))
                .when(ossFileService).downloadFile("md5", "bytes=10-14", OssFileService.SYSTEM_OWNER);

        FileDownloadRangeDto dto = service.downloadFile("md5", "bytes=10-14");

        assertThat(dto.getData()).containsExactly(payload);
        assertThat(dto.getStart()).isEqualTo(10L);
        assertThat(dto.getEnd()).isEqualTo(14L);
        assertThat(dto.getFileSize()).isEqualTo(100L);
        assertThat(dto.getContentType()).isEqualTo("application/pdf");
        assertThat(closed).isTrue();
    }

    @Test
    void downloadFileWithoutRangeDerivesBoundsFromPayload() {
        byte[] payload = {9, 9, 9};
        doReturn(ResponseEntity.ok().body(new InputStreamResource(new ByteArrayInputStream(payload))))
                .when(ossFileService).downloadFile("md5", null, OssFileService.SYSTEM_OWNER);

        FileDownloadRangeDto dto = service.downloadFile("md5", null);

        assertThat(dto.getData()).containsExactly(payload);
        assertThat(dto.getStart()).isZero();
        assertThat(dto.getEnd()).isEqualTo(2L);
        assertThat(dto.getFileSize()).isEqualTo(3L);
    }

    @Test
    void downloadFileReturnsEmptyDtoWhenNotServable() {
        doReturn(ResponseEntity.status(HttpStatus.FORBIDDEN).build())
                .when(ossFileService).downloadFile("md5", null, OssFileService.SYSTEM_OWNER);

        FileDownloadRangeDto dto = service.downloadFile("md5", null);

        assertThat(dto.getData()).isNull();
        assertThat(dto.getStart()).isNull();
    }

    @Test
    void getPresignedPutUrlSignsPutNotGet() {
        when(ossUtils.getPresignedPutUrl("bucket", "obj", 600)).thenReturn("http://put");

        assertThat(service.getPresignedPutUrl("bucket", "obj", 600)).isEqualTo("http://put");
        verify(ossUtils, never()).getPresignedUrl("bucket", "obj", 600);
    }
}
