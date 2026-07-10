package com.xy.lucky.oss.service.impl;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OssFileServiceS3ImplTest {

    @Mock
    private OssUtils ossUtils;
    @Mock
    private RedisUtils redisUtils;
    @Mock
    private OssFileRepository ossFileRepository;

    private OssFileServiceS3Impl service;

    @BeforeEach
    void setUp() {
        service = new OssFileServiceS3Impl();
        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
        ReflectionTestUtils.setField(service, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(service, "ossFileRepository", ossFileRepository);
    }

    @Test
    void cleanupExpiredMultipartUploadsShouldAbortAndDeleteMetadata() {
        OssFilePo expired = OssFilePo.builder()
                .identifier("md5")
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
        verify(ossFileRepository).deleteByIdentifier("md5");
        verify(redisUtils).del("im:oss:multipart:cleanup:lock");
    }
}
