package com.xy.lucky.oss.service.impl;

import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.domain.OssFileUploadProgress;
import com.xy.lucky.oss.domain.mapper.FileVoMapper;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.enums.StorageBucketEnum;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.service.OssFileService;
import com.xy.lucky.oss.util.FileTypeDetector;
import com.xy.lucky.oss.util.MD5Utils;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.oss.util.RedisUtils;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
public class OssFileServiceS3Impl implements OssFileService {

    private static final int CACHE_TTL_SECONDS = 30 * 60;
    private static final String FILE_CACHE_KEY_PREFIX = "im:oss:file:";
    private static final String UPLOAD_LOCK_KEY_PREFIX = "im:oss:upload:lock:";
    private static final String EXPIRED_CLEANUP_LOCK_KEY = "im:oss:multipart:cleanup:lock";
    private static final int EXPIRED_CLEANUP_LOCK_SECONDS = 55;
    private static final int UPLOAD_LOCK_SECONDS = 60;
    /** 合并后类型探测读取的头部字节数（足以覆盖魔数，无需完整文件）。 */
    private static final int CONTENT_SNIFF_BYTES = 64 * 1024;

    @Resource
    private OssUtils ossUtils;

    @Resource
    private RedisUtils redisUtils;

    @Resource
    private OssFileRepository ossFileRepository;

    @Resource
    private FileVoMapper fileVoMapper;

    @Resource
    private OssProperties ossProperties;

    @Resource
    private FileTypeDetector fileTypeDetector;

    @Override
    public FileUploadProgressVo getMultipartUploadProgress(String identifier) {
        log.info("查询文件上传进度 - identifier:{}", identifier);
        OssFilePo ossFilePo = findExistingByIdentifier(identifier);
        OssFileUploadProgress uploadProgress = new OssFileUploadProgress();

        if (Objects.isNull(ossFilePo)) {
            uploadProgress.setIsNew(BoolEnum.YES);
            uploadProgress.setIsFinish(BoolEnum.NO);
            return fileVoMapper.toVo(uploadProgress);
        }

        uploadProgress.setIsNew(BoolEnum.NO);
        Integer isFinish = ossFilePo.getIsFinish();
        uploadProgress.setIsFinish(isFinish);

        if (BoolEnum.YES.equals(isFinish)) {
            String filePath = ossUtils.getPresignedGetUrl(ossFilePo.getBucketName(), ossFilePo.getObjectKey());
            uploadProgress.setPath(filePath);
            return fileVoMapper.toVo(uploadProgress);
        }

        return fileVoMapper.toVo(ossUtils.getMultipartUploadProgress(ossFilePo, uploadProgress));
    }

    @Override
    public FileChunkVo initMultiPartUpload(OssFilePo reqOssFilePo) {
        validateInitInput(reqOssFilePo);
        String identifier = reqOssFilePo.getIdentifier();
        log.info("初始化文件上传 - identifier:{}, fileName:{}", identifier, reqOssFilePo.getFileName());
        if (!tryLockIdentifier(identifier)) {
            throw new FileException(ResultCode.FILE_INITIALIZING, "上传任务正在初始化，请稍后重试 - identifier:" + identifier);
        }

        try {
            OssFilePo existingFile = findExistingByIdentifier(identifier);
            if (existingFile != null) {
                throw new FileException(ResultCode.FILE_ALREADY_UPLOADING, "文件已在上传中 - identifier:" + identifier);
            }

            applyDeclaredType(reqOssFilePo);

            FileChunkVo result;
            if (reqOssFilePo.getPartNum() == 1) {
                result = ossUtils.initUpload(reqOssFilePo);
            } else {
                result = ossUtils.initMultiPartUpload(reqOssFilePo);
            }

            reqOssFilePo.setUploadId(result.getUploadId());
            reqOssFilePo.setIsFinish(BoolEnum.NO);
            reqOssFilePo.setCreateTime(LocalDateTime.now());
            saveOssFileToRedis(reqOssFilePo);
            if (!tryPersist(reqOssFilePo)) {
                evictFileCache(identifier);
                ossUtils.abortMultipartUpload(reqOssFilePo);
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "上传任务元数据保存失败");
            }
            return result;
        } finally {
            unlockIdentifier(identifier);
        }
    }

    @Override
    public FileVo mergeMultipartUpload(String identifier) {
        OssFilePo ossFilePo = getRequiredFileByIdentifier(identifier);
        if (BoolEnum.YES.equals(ossFilePo.getIsFinish())) {
            throw new FileException(ResultCode.FILE_ALREADY_MERGED, "文件已完成合并，identifier=" + identifier);
        }

        String path = ossUtils.mergeOssFileUpload(ossFilePo);
        enforceMergedContentType(ossFilePo);
        ossFilePo.setIsFinish(BoolEnum.YES);
        saveOssFileToRedis(ossFilePo);
        if (!tryPersist(ossFilePo)) {
            evictFileCache(identifier);
            ossUtils.deleteObjectQuietly(ossFilePo.getBucketName(), ossFilePo.getObjectKey());
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件元数据保存失败");
        }
        FileVo vo = fileVoMapper.toVo(ossFilePo);
        vo.setPath(path);
        return vo;
    }

    @Override
    public FileVo isExits(String identifier) {
        OssFilePo ossFilePo = findExistingByIdentifier(identifier);
        if (ossFilePo != null && ossUtils.checkObjectExists(ossFilePo)) {
            return buildFileVo(ossFilePo);
        }
        throw new FileException(ResultCode.FILE_NOT_FOUND, "文件不存在");
    }

    @Override
    public FileVo uploadFile(String identifier, MultipartFile file) {
        validateUploadInput(identifier, file);
        String originalFilename = file.getOriginalFilename();
        log.info("[文件上传] 开始上传文件 文件名: {}, 文件大小: {}", originalFilename, file.getSize());

        OssFilePo ossFilePoByIdentifier = findExistingByIdentifier(identifier);
        if (Objects.nonNull(ossFilePoByIdentifier)) {
            return buildFileVo(ossFilePoByIdentifier);
        }

        FileTypeDetector.DetectedFileType detectedFileType = fileTypeDetector.detect(file);
        fileTypeDetector.validateByScene(detectedFileType, FileTypeDetector.UploadScene.FILE);

        String suffix = detectedFileType.extension();
        String bucketName = ossUtils.getOrCreateBucketByCode(detectedFileType.bucketCode());
        String fileName = ossUtils.nextObjectNameToken() + "." + suffix;
        String objectName = ossUtils.getObjectName(ossUtils.generatePath(), fileName);

        try {
            ossUtils.uploadFile(bucketName, objectName, file.getInputStream(), detectedFileType.mimeType(), file.getSize());

            OssFilePo ossFilePo = OssFilePo.builder()
                    .identifier(identifier)
                    .fileName(originalFilename)
                    .fileType(detectedFileType.bucketCode())
                    .bucketName(bucketName)
                    .objectKey(objectName)
                    .contentType(detectedFileType.mimeType())
                    .suffix(suffix)
                    .fileSize(file.getSize())
                    .partNum(1)
                    .isFinish(BoolEnum.YES)
                    .build();

            saveOssFileToRedis(ossFilePo);
            if (!tryPersist(ossFilePo)) {
                evictFileCache(identifier);
                ossUtils.deleteObjectQuietly(bucketName, objectName);
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件元数据保存失败");
            }
            return buildFileVo(ossFilePo);
        } catch (Exception e) {
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件上传失败: " + e.getMessage());
        }
    }

    @Override
    public ResponseEntity<?> downloadFile(String identifier, String range) {
        if (!StringUtils.hasText(identifier)) {
            return ResponseEntity.badRequest().build();
        }
        OssFilePo ossFilePo = findExistingByIdentifier(identifier);
        if (ossFilePo != null && ossUtils.checkObjectExists(ossFilePo)) {
            return ossUtils.download(ossFilePo, range);
        }
        return ResponseEntity.notFound().build();
    }

    @Override
    public FileVo getFileMd5(MultipartFile file) {
        return FileVo.builder().identifier(MD5Utils.getMD5(file)).build();
    }

    @Override
    public FileVo getPresignedPutUrl(String identifier) {
        OssFilePo file = getRequiredFileByIdentifier(identifier);
        return FileVo.builder()
                .identifier(identifier)
                .path(ossUtils.getPresignedUrl(file.getBucketName(), file.getObjectKey(), ossProperties.getPresignedUrlExpiry()))
                .build();
    }

    private FileVo buildFileVo(OssFilePo entity) {
        return fileVoMapper.toVo(entity)
                .setPath(ossUtils.getPresignedUrl(entity.getBucketName(), entity.getObjectKey(), ossProperties.getPresignedUrlExpiry()));
    }

    /**
     * 校验上传请求参数与文件摘要。
     *
     * @param identifier 文件 MD5
     * @param file       上传文件
     */
    private void validateUploadInput(String identifier, MultipartFile file) {
        if (file == null || file.isEmpty() || !StringUtils.hasText(identifier)) {
            throw new FileException(ResultCode.PARAM_ERROR, "文件或文件md5不能为空");
        }
        MD5Utils.checkMD5(identifier, file);
    }

    private void validateInitInput(OssFilePo reqOssFilePo) {
        if (reqOssFilePo == null) {
            throw new FileException(ResultCode.PARAM_ERROR, "初始化参数不能为空");
        }
        if (!StringUtils.hasText(reqOssFilePo.getIdentifier())) {
            throw new FileException(ResultCode.PARAM_ERROR, "文件md5不能为空");
        }
        if (!StringUtils.hasText(reqOssFilePo.getFileName())) {
            throw new FileException(ResultCode.PARAM_ERROR, "文件名不能为空");
        }
        if (reqOssFilePo.getPartNum() == null || reqOssFilePo.getPartNum() < 1) {
            throw new FileException(ResultCode.PARAM_ERROR, "分片数量必须大于0");
        }
    }

    /**
     * 分片初始化阶段的声明式类型门槛。
     * <p>
     * 依据客户端声明的类型确定桶与对象后缀（对象键始终由服务端随机 token 生成，不含客户端文件名），
     * 并在此做一次白名单快速失败校验。真正的可信校验发生在合并后对象头部字节的魔数探测。
     *
     * @param req 初始化请求
     */
    private void applyDeclaredType(OssFilePo req) {
        String declaredMime = fileTypeDetector.resolveDeclaredMimeType(req.getContentType(), req.getFileName());
        fileTypeDetector.validateByScene(declaredMime, FileTypeDetector.UploadScene.FILE);
        StorageBucketEnum bucketEnum = StorageBucketEnum.fromMimeType(declaredMime).orElse(StorageBucketEnum.OTHER);
        req.setContentType(declaredMime);
        req.setFileType(bucketEnum.getCode());
        req.setSuffix(fileTypeDetector.resolveExtensionByMimeType(declaredMime));
    }

    /**
     * 合并完成后基于对象真实内容（魔数）复核类型：
     * <ol>
     *   <li>探测头部字节的真实 MIME，按场景白名单校验，非白名单则删除对象并拒绝；</li>
     *   <li>将存储的 Content-Type 锁定为探测出的可信值，杜绝多态文件（polyglot）以
     *       客户端声明的 text/html 等类型被直链渲染导致的存储型 XSS；</li>
     *   <li>用真实类型回写元数据，保持记录与对象内容一致。</li>
     * </ol>
     *
     * @param ossFilePo 已合并的文件记录
     */
    private void enforceMergedContentType(OssFilePo ossFilePo) {
        String bucket = ossFilePo.getBucketName();
        String object = ossFilePo.getObjectKey();
        FileTypeDetector.DetectedFileType detected;
        try {
            byte[] head = ossUtils.readObjectHead(bucket, object, CONTENT_SNIFF_BYTES);
            detected = fileTypeDetector.detect(head);
            fileTypeDetector.validateByScene(detected, FileTypeDetector.UploadScene.FILE);
            ossUtils.setObjectContentType(bucket, object, detected.mimeType());
        } catch (FileException e) {
            discardRejectedUpload(ossFilePo);
            throw e;
        } catch (Exception e) {
            discardRejectedUpload(ossFilePo);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件内容校验失败: " + e.getMessage());
        }
        ossFilePo.setContentType(detected.mimeType());
        ossFilePo.setSuffix(detected.extension());
        ossFilePo.setFileType(detected.bucketCode());
    }

    /**
     * 丢弃未通过内容校验的上传：删除对象、清理缓存与元数据记录。
     *
     * @param ossFilePo 文件记录
     */
    private void discardRejectedUpload(OssFilePo ossFilePo) {
        ossUtils.deleteObjectQuietly(ossFilePo.getBucketName(), ossFilePo.getObjectKey());
        evictFileCache(ossFilePo.getIdentifier());
        try {
            ossFileRepository.deleteByIdentifier(ossFilePo.getIdentifier());
        } catch (Exception e) {
            log.warn("删除非法上传记录失败 - identifier:{}, error:{}", ossFilePo.getIdentifier(), e.getMessage());
        }
    }

    private OssFilePo findExistingByIdentifier(String identifier) {
        if (!StringUtils.hasText(identifier)) {
            return null;
        }
        OssFilePo ossFilePo = Optional.ofNullable((OssFilePo) redisUtils.get(fileCacheKey(identifier)))
                .or(() -> ossFileRepository.findByIdentifier(identifier))
                .orElse(null);
        if (ossFilePo != null) {
            saveOssFileToRedis(ossFilePo);
        }
        if (isExpiredPendingUpload(ossFilePo)) {
            cleanupExpiredUpload(ossFilePo, "on-read");
            return null;
        }
        keepAlivePendingUpload(ossFilePo);
        return ossFilePo;
    }

    private OssFilePo getRequiredFileByIdentifier(String identifier) {
        return Optional.ofNullable(findExistingByIdentifier(identifier))
                .orElseThrow(() -> new FileException(ResultCode.FILE_NOT_FOUND, "文件不存在"));
    }

    private void saveOssFileToRedis(OssFilePo ossFilePo) {
        redisUtils.set(fileCacheKey(ossFilePo.getIdentifier()), ossFilePo, CACHE_TTL_SECONDS);
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void cleanupExpiredMultipartUploads() {
        boolean locked = redisUtils.setIfAbsent(EXPIRED_CLEANUP_LOCK_KEY, "1", EXPIRED_CLEANUP_LOCK_SECONDS);
        if (!locked) {
            return;
        }
        try {
            LocalDateTime deadline = LocalDateTime.now().minusSeconds(CACHE_TTL_SECONDS);
            List<OssFilePo> expiredTasks = ossFileRepository
                    .findTop200ByIsFinishAndCreateTimeBeforeOrderByCreateTimeAsc(BoolEnum.NO, deadline);
            for (OssFilePo task : expiredTasks) {
                cleanupExpiredUpload(task, "scheduled");
            }
        } catch (Exception e) {
            log.warn("清理过期分片任务失败: {}", e.getMessage());
        } finally {
            redisUtils.del(EXPIRED_CLEANUP_LOCK_KEY);
        }
    }

    private boolean tryPersist(OssFilePo ossFilePo) {
        try {
            ossFileRepository.findByIdentifier(ossFilePo.getIdentifier())
                    .map(OssFilePo::getId)
                    .ifPresent(ossFilePo::setId);
            ossFileRepository.save(ossFilePo);
            return true;
        } catch (Exception ex) {
            log.warn("保存文件记录失败 - identifier:{}, error:{}", ossFilePo.getIdentifier(), ex.getMessage());
            return false;
        }
    }

    private boolean isExpiredPendingUpload(OssFilePo ossFilePo) {
        if (ossFilePo == null || BoolEnum.YES.equals(ossFilePo.getIsFinish())) {
            return false;
        }
        LocalDateTime activeTime = ossFilePo.getCreateTime();
        if (activeTime == null) {
            return false;
        }
        return activeTime.isBefore(LocalDateTime.now().minusSeconds(CACHE_TTL_SECONDS));
    }

    private void keepAlivePendingUpload(OssFilePo ossFilePo) {
        if (ossFilePo == null || BoolEnum.YES.equals(ossFilePo.getIsFinish())) {
            return;
        }
        ossFilePo.setCreateTime(LocalDateTime.now());
        saveOssFileToRedis(ossFilePo);
        tryPersist(ossFilePo);
    }

    private void cleanupExpiredUpload(OssFilePo ossFilePo, String source) {
        if (ossFilePo == null) {
            return;
        }
        try {
            ossUtils.abortMultipartUpload(ossFilePo);
        } catch (Exception e) {
            log.warn("中止过期分片任务失败 - source:{}, identifier:{}, error:{}", source, ossFilePo.getIdentifier(), e.getMessage());
        }
        evictFileCache(ossFilePo.getIdentifier());
        try {
            ossFileRepository.deleteByIdentifier(ossFilePo.getIdentifier());
        } catch (Exception e) {
            log.warn("删除过期分片任务记录失败 - source:{}, identifier:{}, error:{}", source, ossFilePo.getIdentifier(), e.getMessage());
        }
    }

    private boolean tryLockIdentifier(String identifier) {
        return redisUtils.setIfAbsent(uploadLockKey(identifier), "1", UPLOAD_LOCK_SECONDS);
    }

    private void unlockIdentifier(String identifier) {
        redisUtils.del(uploadLockKey(identifier));
    }

    private void evictFileCache(String identifier) {
        redisUtils.del(fileCacheKey(identifier));
    }

    private String fileCacheKey(String identifier) {
        return FILE_CACHE_KEY_PREFIX + identifier;
    }

    private String uploadLockKey(String identifier) {
        return UPLOAD_LOCK_KEY_PREFIX + identifier;
    }
}
