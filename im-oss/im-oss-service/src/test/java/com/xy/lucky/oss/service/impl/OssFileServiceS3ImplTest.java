package com.xy.lucky.oss.service.impl;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.client.ObjectUrlResolver;
import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.domain.mapper.FileVoMapper;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.enums.ScanStatus;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.risk.FileUploadRiskGuard;
import com.xy.lucky.oss.scan.FileScanService;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OssFileServiceS3ImplTest {

    private static final int SNIFF_BYTES = 64 * 1024;
    private static final String IDENTIFIER = "md5";
    private static final String OWNER = "u1";
    private static final String BUCKET = "2026-image";
    private static final String OBJECT = "2026/07/18/OBJTOKEN.gif";
    // 缓存/锁键均按 (owner, identifier) 维度
    private static final String FILE_CACHE_KEY = "im:oss:file:u1:md5";
    private static final String MERGE_LOCK_KEY = "im:oss:merge:lock:u1:md5";
    private static final String UPLOAD_LOCK_KEY = "im:oss:upload:lock:u1:md5";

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
    @Mock
    private OssProperties ossProperties;
    @Mock
    private FileScanService fileScanService;
    @Mock
    private ObjectUrlResolver objectUrlResolver;
    @Mock
    private FileUploadRiskGuard fileUploadRiskGuard;

    private OssFileServiceS3Impl service;

    @BeforeEach
    void setUp() {
        service = new OssFileServiceS3Impl();
        ReflectionTestUtils.setField(service, "ossUtils", ossUtils);
        ReflectionTestUtils.setField(service, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(service, "ossFileRepository", ossFileRepository);
        ReflectionTestUtils.setField(service, "fileTypeDetector", fileTypeDetector);
        ReflectionTestUtils.setField(service, "fileVoMapper", fileVoMapper);
        ReflectionTestUtils.setField(service, "ossProperties", ossProperties);
        ReflectionTestUtils.setField(service, "fileScanService", fileScanService);
        ReflectionTestUtils.setField(service, "objectUrlResolver", objectUrlResolver);
        ReflectionTestUtils.setField(service, "fileUploadRiskGuard", fileUploadRiskGuard);
    }

    @Test
    void cleanupExpiredMultipartUploadsShouldAbortAndDeleteMetadata() {
        OssFilePo expired = OssFilePo.builder()
                .ownerId(OWNER)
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
        verify(redisUtils).del(FILE_CACHE_KEY);
        verify(ossFileRepository).deleteByOwnerIdAndIdentifier(OWNER, IDENTIFIER);
        verify(redisUtils).del("im:oss:multipart:cleanup:lock");
    }

    @Test
    void initMultiPartUploadShouldRejectNonWhitelistedDeclaredTypeBeforeCreatingObject() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("evil.html")
                .contentType("text/html")
                .fileSize(12L * 1024 * 1024)
                .partSize(6L * 1024 * 1024)
                .partNum(2)
                .build();

        when(redisUtils.setIfAbsent(eq(UPLOAD_LOCK_KEY), eq("1"), eq(60L))).thenReturn(true);
        when(fileTypeDetector.resolveDeclaredMimeType("text/html", "evil.html")).thenReturn("text/html");
        doThrow(new FileException(ResultCode.FILE_OPERATION_FAILED, "文件不支持该文件类型"))
                .when(fileTypeDetector).validateByScene(eq("text/html"), eq(FileTypeDetector.UploadScene.FILE));

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);

        verify(ossUtils, never()).initUpload(any());
        verify(ossUtils, never()).initMultiPartUpload(any());
        verify(redisUtils).del(UPLOAD_LOCK_KEY);
    }

    @Test
    void mergeShouldRejectAndDeleteObjectWhenRealContentNotWhitelisted() {
        OssFilePo po = pendingUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(po);
        when(redisUtils.setIfAbsent(eq(MERGE_LOCK_KEY), eq("1"), eq(300L))).thenReturn(true);
        when(ossUtils.mergeOssFileUpload(po)).thenReturn("http://presigned");
        when(ossUtils.readObjectHead(eq(BUCKET), eq(OBJECT), eq(SNIFF_BYTES)))
                .thenReturn(new byte[]{'<', 'h', 't', 'm', 'l', '>'});
        when(fileTypeDetector.detect(any(byte[].class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("text/html", "html", "document"));
        doThrow(new FileException(ResultCode.FILE_OPERATION_FAILED, "文件不支持该文件类型"))
                .when(fileTypeDetector)
                .validateByScene(any(FileTypeDetector.DetectedFileType.class), eq(FileTypeDetector.UploadScene.FILE));

        assertThatThrownBy(() -> service.mergeMultipartUpload(IDENTIFIER, OWNER)).isInstanceOf(FileException.class);

        verify(ossUtils).deleteObjectQuietly(BUCKET, OBJECT);
        verify(ossFileRepository).deleteByOwnerIdAndIdentifier(OWNER, IDENTIFIER);
        verify(ossUtils, never()).setObjectContentType(anyString(), anyString(), anyString());
    }

    @Test
    void mergeShouldPinDetectedContentTypeWhenRealContentWhitelisted() {
        OssFilePo po = pendingUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(po);
        when(redisUtils.setIfAbsent(eq(MERGE_LOCK_KEY), eq("1"), eq(300L))).thenReturn(true);
        when(ossUtils.mergeOssFileUpload(po)).thenReturn("http://presigned");
        when(ossUtils.readObjectHead(eq(BUCKET), eq(OBJECT), eq(SNIFF_BYTES)))
                .thenReturn(new byte[]{'G', 'I', 'F', '8', '9', 'a'});
        when(fileTypeDetector.detect(any(byte[].class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("image/gif", "gif", "image"));
        when(fileScanService.initialStatusForMerge()).thenReturn(ScanStatus.PASSED);
        when(fileVoMapper.toVo(po)).thenReturn(new FileVo());
        FileVo vo = service.mergeMultipartUpload(IDENTIFIER, OWNER);

        verify(ossUtils).setObjectContentType(BUCKET, OBJECT, "image/gif");
        verify(ossUtils, never()).deleteObjectQuietly(anyString(), anyString());
        verify(fileScanService).submit(po);
        // 扫描关闭：合并即 PASSED，可服务，下发下载地址
        assertThat(vo.getPath()).isEqualTo("http://presigned");
        assertThat(po.getContentType()).isEqualTo("image/gif");
        assertThat(po.getIsFinish()).isEqualTo(BoolEnum.YES);
        assertThat(po.getScanStatus()).isEqualTo(ScanStatus.PASSED.name());
    }

    @Test
    void mergeShouldWithholdPathAndSubmitScanWhenScanEnabled() {
        OssFilePo po = pendingUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(po);
        when(redisUtils.setIfAbsent(eq(MERGE_LOCK_KEY), eq("1"), eq(300L))).thenReturn(true);
        when(ossUtils.mergeOssFileUpload(po)).thenReturn("http://presigned");
        when(ossUtils.readObjectHead(eq(BUCKET), eq(OBJECT), eq(SNIFF_BYTES)))
                .thenReturn(new byte[]{'G', 'I', 'F', '8', '9', 'a'});
        when(fileTypeDetector.detect(any(byte[].class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("image/gif", "gif", "image"));
        when(fileScanService.initialStatusForMerge()).thenReturn(ScanStatus.PENDING);
        when(fileVoMapper.toVo(po)).thenReturn(new FileVo());

        FileVo vo = service.mergeMultipartUpload(IDENTIFIER, OWNER);

        verify(fileScanService).submit(po);
        // 扫描开启：合并进入 PENDING，扫描通过前不下发下载地址
        assertThat(po.getScanStatus()).isEqualTo(ScanStatus.PENDING.name());
        assertThat(vo.getPath()).isNull();
    }

    @Test
    void mergeShouldReplayAsSuccessWhenAlreadyFinished() {
        OssFilePo finished = finishedUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(finished);
        when(ossProperties.getPresignedUrlExpiry()).thenReturn(3600);
        when(objectUrlResolver.resolve(BUCKET, OBJECT, 3600)).thenReturn("http://presigned-get");
        when(fileVoMapper.toVo(finished)).thenReturn(new FileVo());

        FileVo vo = service.mergeMultipartUpload(IDENTIFIER, OWNER);

        assertThat(vo.getPath()).isEqualTo("http://presigned-get");
        // 幂等重放：既不重复合并，也不抢合并锁
        verify(ossUtils, never()).mergeOssFileUpload(any());
        verify(redisUtils, never()).setIfAbsent(anyString(), any(), anyLong());
    }

    @Test
    void isExitsShouldRejectUnfinishedUpload() {
        OssFilePo pending = pendingUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(pending);

        assertThatThrownBy(() -> service.isExits(IDENTIFIER, OWNER)).isInstanceOf(FileException.class);
        // 未完成合并（未做内容校验）的会话不得触达对象存在性检查，更不得直链发出
        verify(ossUtils, never()).checkObjectExists(any());
    }

    @Test
    void isExitsShouldTreatInfectedFileAsMiss() {
        OssFilePo infected = finishedUpload();
        infected.setScanStatus(ScanStatus.INFECTED.name());
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(infected);

        assertThatThrownBy(() -> service.isExits(IDENTIFIER, OWNER)).isInstanceOf(FileException.class);
        // 命中病毒/未通过扫描的文件不得被秒传复用，且短路不触达对象存在性检查
        verify(ossUtils, never()).checkObjectExists(any());
    }

    @Test
    void isExitsShouldReturnFileWhenFinishedAndObjectPresent() {
        OssFilePo finished = finishedUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(finished);
        when(ossUtils.checkObjectExists(finished)).thenReturn(true);
        when(ossProperties.getPresignedUrlExpiry()).thenReturn(3600);
        when(objectUrlResolver.resolve(BUCKET, OBJECT, 3600)).thenReturn("http://presigned-get");
        when(fileVoMapper.toVo(finished)).thenReturn(new FileVo());

        FileVo vo = service.isExits(IDENTIFIER, OWNER);

        assertThat(vo.getPath()).isEqualTo("http://presigned-get");
    }

    @Test
    void isExitsShouldMissWhenAnotherOwner() {
        // 属主维度隔离：调用者属主下无该文件（缓存/仓储均查不到）→ 秒传未命中，杜绝凭 MD5 读他人文件
        when(redisUtils.get("im:oss:file:u2:md5")).thenReturn(null);
        when(ossFileRepository.findByOwnerIdAndIdentifier("u2", IDENTIFIER)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.isExits(IDENTIFIER, "u2")).isInstanceOf(FileException.class);
        verify(ossUtils, never()).checkObjectExists(any());
    }

    // ---------- isFinish 门控 ----------

    @Test
    void downloadShouldReturnNotFoundForUnfinishedUploadEvenIfObjectExists() {
        OssFilePo pending = pendingUpload();
        when(redisUtils.get(FILE_CACHE_KEY)).thenReturn(pending);

        ResponseEntity<?> resp = service.downloadFile(IDENTIFIER, null, OWNER);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        // 未完成合并的会话不触达对象存在性检查，更不下载
        verify(ossUtils, never()).checkObjectExists(any());
        verify(ossUtils, never()).download(any(), any());
    }

    @Test
    void uploadFastPathShouldNotReplayUnfinishedSessionButSupersedeIt() throws Exception {
        byte[] gif = {'G', 'I', 'F', '8', '9', 'a'};
        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "a.gif", "image/gif", gif);
        String md5 = MD5Utils.getMD5(file);
        OssFilePo pending = pendingUpload();
        pending.setIdentifier(md5);
        when(redisUtils.get("im:oss:file:u1:" + md5)).thenReturn(pending);
        when(fileTypeDetector.detect(any(org.springframework.web.multipart.MultipartFile.class)))
                .thenReturn(new FileTypeDetector.DetectedFileType("image/gif", "gif", "image"));
        when(ossUtils.getOrCreateBucketByCode("image")).thenReturn(BUCKET);
        when(ossUtils.nextObjectNameToken()).thenReturn("NEWTOKEN");
        when(ossUtils.generatePath()).thenReturn("2026/08/16/");
        when(ossUtils.getObjectName("2026/08/16/", "NEWTOKEN.gif")).thenReturn("2026/08/16/NEWTOKEN.gif");
        when(fileScanService.initialStatusForMerge()).thenReturn(ScanStatus.PASSED);
        when(fileVoMapper.toVo(any(OssFilePo.class))).thenReturn(new FileVo());
        when(ossProperties.getPresignedUrlExpiry()).thenReturn(3600);
        when(objectUrlResolver.resolve(eq(BUCKET), eq("2026/08/16/NEWTOKEN.gif"), eq(3600))).thenReturn("http://new");

        FileVo vo = service.uploadFile(md5, file, OWNER);

        // 未完成会话被取代：中止旧会话 + 删旧记录，随后走正常上传并下发新对象地址
        verify(ossUtils).abortMultipartUpload(pending);
        verify(ossFileRepository).deleteByOwnerIdAndIdentifier(OWNER, md5);
        verify(ossUtils).uploadFile(eq(BUCKET), eq("2026/08/16/NEWTOKEN.gif"), any(), eq("image/gif"), eq((long) gif.length));
        assertThat(vo.getPath()).isEqualTo("http://new");
    }

    @Test
    void buildFileVoShouldWithholdPathForUnfinishedRecord() {
        // 已完成快路径复用 buildFileVo：即便 scanStatus 可服务，未完成合并的记录也不得下发地址
        OssFilePo pending = pendingUpload();
        pending.setScanStatus(ScanStatus.PASSED.name());
        FileVo vo = new FileVo();
        when(fileVoMapper.toVo(pending)).thenReturn(vo);

        FileVo built = ReflectionTestUtils.invokeMethod(service, "buildFileVo", pending);

        assertThat(built.getPath()).isNull();
        verify(objectUrlResolver, never()).resolve(anyString(), anyString(), anyInt());
    }

    @Test
    void initShouldClearScanStatusAndLeaveScanStateToMerge() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("a.gif")
                .contentType("image/gif")
                .fileSize(1024L)
                .partNum(1)
                .scanStatus(ScanStatus.PASSED.name()) // 客户端伪造
                .build();
        when(redisUtils.setIfAbsent(eq(UPLOAD_LOCK_KEY), eq("1"), eq(60L))).thenReturn(true);
        when(fileTypeDetector.resolveDeclaredMimeType("image/gif", "a.gif")).thenReturn("image/gif");
        when(fileTypeDetector.resolveExtensionByMimeType("image/gif")).thenReturn("gif");
        when(ossUtils.initUpload(req)).thenReturn(com.xy.lucky.rpc.api.oss.vo.FileChunkVo.builder().uploadId("U1").build());
        when(ossProperties.getMaxMultipartSize()).thenReturn(null);

        service.initMultiPartUpload(req, OWNER);

        // 初始化不进入扫描状态机（扫描关闭时 PENDING 无人推进），不可消费性由 isFinish=NO 门控
        assertThat(req.getScanStatus()).isNull();
        assertThat(req.getIsFinish()).isEqualTo(BoolEnum.NO);
    }

    // ---------- fileSize 必填与上限 ----------

    @Test
    void initShouldRejectMissingFileSize() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("a.gif")
                .partNum(1)
                .build();

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);
        verify(ossUtils, never()).initUpload(any());
    }

    @Test
    void initShouldRejectFileSizeAboveConfiguredMax() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("huge.bin")
                .fileSize(11L * 1024 * 1024)
                .partSize(10L * 1024 * 1024)
                .partNum(2)
                .build();
        when(ossProperties.getMaxMultipartSize()).thenReturn(org.springframework.util.unit.DataSize.ofMegabytes(10));

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);
        verify(redisUtils, never()).setIfAbsent(anyString(), any(), anyLong());
        verify(ossUtils, never()).initMultiPartUpload(any());
    }

    @Test
    void initShouldRejectPartNumExceedingObjectStorageLimit() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("big.zip")
                .partNum(10001)
                .build();

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);
        // 参数校验发生在加锁与创建上传会话之前
        verify(redisUtils, never()).setIfAbsent(anyString(), any(), anyLong());
        verify(ossUtils, never()).initMultiPartUpload(any());
    }

    @Test
    void initShouldRejectPartSizeBelowFiveMiBForMultipart() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("big.zip")
                .fileSize(2L * 1024 * 1024)
                .partNum(2)
                .partSize(1024L * 1024) // 1MiB < 5MiB
                .build();

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);
        verify(ossUtils, never()).initMultiPartUpload(any());
    }

    @Test
    void initShouldRejectPartCountInconsistentWithFileSize() {
        OssFilePo req = OssFilePo.builder()
                .identifier(IDENTIFIER)
                .fileName("big.zip")
                .fileSize(100L * 1024 * 1024) // 100MiB
                .partSize(16L * 1024 * 1024)  // 16MiB -> 需要 7 片
                .partNum(3)                    // 声明 3 片，不自洽
                .build();

        assertThatThrownBy(() -> service.initMultiPartUpload(req, OWNER)).isInstanceOf(FileException.class);
        verify(ossUtils, never()).initMultiPartUpload(any());
    }

    private OssFilePo pendingUpload() {
        return OssFilePo.builder()
                .ownerId(OWNER)
                .identifier(IDENTIFIER)
                .bucketName(BUCKET)
                .objectKey(OBJECT)
                .uploadId("UPLOAD1")
                .partNum(2)
                .isFinish(BoolEnum.NO)
                .createTime(LocalDateTime.now())
                .build();
    }

    private OssFilePo finishedUpload() {
        return OssFilePo.builder()
                .ownerId(OWNER)
                .identifier(IDENTIFIER)
                .bucketName(BUCKET)
                .objectKey(OBJECT)
                .uploadId("UPLOAD1")
                .partNum(2)
                .isFinish(BoolEnum.YES)
                .createTime(LocalDateTime.now())
                .build();
    }
}
