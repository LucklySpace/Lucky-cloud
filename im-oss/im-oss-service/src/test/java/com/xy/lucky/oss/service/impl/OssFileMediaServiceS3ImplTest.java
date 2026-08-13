package com.xy.lucky.oss.service.impl;

import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.client.ObjectUrlResolver;
import com.xy.lucky.oss.domain.mapper.FileVoMapper;
import com.xy.lucky.oss.domain.po.OssFileImagePo;
import com.xy.lucky.oss.repository.OssFileImageRepository;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.review.ImageContentReviewService;
import com.xy.lucky.oss.review.ImageReviewResult;
import com.xy.lucky.oss.util.FileTypeDetector;
import com.xy.lucky.oss.util.MD5Utils;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OssFileMediaServiceS3ImplTest {

    @Mock
    private OssUtils ossUtils;
    @Mock
    private OssProperties ossProperties;
    @Mock
    private OssFileImageRepository ossFileImageRepository;
    @Mock
    private OssFileRepository ossFileRepository;
    @Mock
    private FileVoMapper fileVoMapper;
    @Mock
    private RedisUtils redisUtils;
    @Mock
    private FileTypeDetector fileTypeDetector;
    @Mock
    private ImageContentReviewService imageContentReviewService;
    @Mock
    private ObjectUrlResolver objectUrlResolver;

    private OssFileMediaServiceS3Impl service;

    @BeforeEach
    void setUp() {
        service = new OssFileMediaServiceS3Impl();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.initialize();

        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
        ReflectionTestUtils.setField(service, "ossProperties", ossProperties);
        ReflectionTestUtils.setField(service, "ossFileImageRepository", ossFileImageRepository);
        ReflectionTestUtils.setField(service, "ossFileRepository", ossFileRepository);
        ReflectionTestUtils.setField(service, "fileVoMapper", fileVoMapper);
        ReflectionTestUtils.setField(service, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(service, "executor", executor);
        ReflectionTestUtils.setField(service, "fileTypeDetector", fileTypeDetector);
        ReflectionTestUtils.setField(service, "imageContentReviewService", imageContentReviewService);
        ReflectionTestUtils.setField(service, "objectUrlResolver", objectUrlResolver);
        ReflectionTestUtils.setField(service, "imageProcessingStrategyMap", Map.of());
    }

    @Test
    void uploadAvatarShouldPassContentLengthToOss() {
        byte[] content = "avatar-image".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", content);
        String identifier = MD5Utils.getMD5(file);

        when(ossFileImageRepository.findByIdentifier(identifier)).thenReturn(Optional.empty());
        when(imageContentReviewService.review(any(), any(), any())).thenReturn(ImageReviewResult.skipped());
        when(fileTypeDetector.detect(file)).thenReturn(new FileTypeDetector.DetectedFileType("image/png", "png", "image"));
        when(ossUtils.getOrCreateBucketByAvatar()).thenReturn("avatar-bucket");
        when(ossFileImageRepository.save(any(OssFileImagePo.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fileVoMapper.toVo(any(OssFileImagePo.class))).thenReturn(FileVo.builder().identifier(identifier).build());
        when(objectUrlResolver.resolve(eq("avatar-bucket"), anyString(), anyInt()))
                .thenReturn("https://oss.example.com/avatar.png");

        FileVo result = service.uploadAvatar(identifier, file);

        assertEquals("https://oss.example.com/avatar.png", result.getPath());
        verify(ossUtils).uploadFile(eq("avatar-bucket"), anyString(), any(InputStream.class), eq("image/png"), eq((long) content.length));
    }
}
