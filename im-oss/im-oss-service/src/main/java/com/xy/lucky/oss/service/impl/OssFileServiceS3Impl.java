package com.xy.lucky.oss.service.impl;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.client.ObjectUrlResolver;
import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.domain.OssFileUploadProgress;
import com.xy.lucky.oss.domain.mapper.FileVoMapper;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.BoolEnum;
import com.xy.lucky.oss.enums.ScanStatus;
import com.xy.lucky.oss.enums.StorageBucketEnum;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.oss.repository.OssFileRepository;
import com.xy.lucky.oss.risk.FileUploadRiskGuard;
import com.xy.lucky.oss.scan.FileScanService;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * S3 兼容对象存储的文件服务。
 * <p>
 * <b>对象级授权（租户维度）</b>：文件记录以 {@code (owner_id, identifier)} 为唯一维度，所有查找都按
 * 属主收口（{@link #findExisting}）。因此调用者只能命中自己属主下的文件——「凭 MD5 读他人文件」的
 * IDOR 在查询层即被杜绝；秒传/去重限定在同一属主内（对齐文档「默认按租户维度去重」）。
 * 文件的对外分享由消息层的会话 ACL + 内嵌预签名 URL 承载，不经本服务的 by-identifier 端点，故不受影响。
 */
@Slf4j
@Service
public class OssFileServiceS3Impl implements OssFileService {

    private static final int CACHE_TTL_SECONDS = 30 * 60;
    private static final String FILE_CACHE_KEY_PREFIX = "im:oss:file:";
    private static final String UPLOAD_LOCK_KEY_PREFIX = "im:oss:upload:lock:";
    private static final String MERGE_LOCK_KEY_PREFIX = "im:oss:merge:lock:";
    private static final String EXPIRED_CLEANUP_LOCK_KEY = "im:oss:multipart:cleanup:lock";
    private static final int EXPIRED_CLEANUP_LOCK_SECONDS = 55;
    private static final int UPLOAD_LOCK_SECONDS = 60;
    /** 合并锁 TTL：需覆盖大文件 complete 与合并后 Content-Type 重写（服务端拷贝）的耗时。 */
    private static final int MERGE_LOCK_SECONDS = 5 * 60;
    /** S3/OSS 协议约束：单次分片上传最多 10000 个分片。 */
    private static final int S3_MAX_PART_COUNT = 10_000;
    /** S3/OSS 协议约束：除最后一片外，每个分片至少 5 MiB，否则 complete 会被对象存储拒绝。 */
    private static final long S3_MIN_PART_SIZE_BYTES = 5L * 1024 * 1024;
    /** 合并后类型探测读取的头部字节数（足以覆盖魔数，无需完整文件）。 */
    private static final int CONTENT_SNIFF_BYTES = 64 * 1024;
    /** 分片上传声明大小上限兜底值（5GB），正常由 {@code lucky.im.oss.max-multipart-size} 配置。 */
    private static final long DEFAULT_MAX_MULTIPART_BYTES = 5L * 1024 * 1024 * 1024;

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
    private ObjectUrlResolver objectUrlResolver;

    @Resource
    private FileTypeDetector fileTypeDetector;

    @Resource
    private FileScanService fileScanService;

    @Resource
    private FileUploadRiskGuard fileUploadRiskGuard;

    @Override
    public FileUploadProgressVo getMultipartUploadProgress(String identifier, String ownerId) {
        log.info("查询文件上传进度 - owner:{}, identifier:{}", ownerId, identifier);
        OssFilePo ossFilePo = findExisting(ownerId, identifier);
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
            // 已完成合并：暴露扫描状态；仅在扫描通过（可服务）时才下发下载地址
            uploadProgress.setScanStatus(ossFilePo.getScanStatus());
            if (isServable(ossFilePo)) {
                uploadProgress.setPath(ossUtils.getPresignedGetUrl(ossFilePo.getBucketName(), ossFilePo.getObjectKey()));
            }
            return fileVoMapper.toVo(uploadProgress);
        }

        return fileVoMapper.toVo(ossUtils.getMultipartUploadProgress(ossFilePo, uploadProgress));
    }

    @Override
    public FileChunkVo initMultiPartUpload(OssFilePo reqOssFilePo, String ownerId) {
        validateInitInput(reqOssFilePo);
        requireOwner(ownerId);
        reqOssFilePo.setOwnerId(ownerId);
        // 受理入口风控：FILE_UPLOAD 频控 / LIMIT_UPLOAD 处罚在此生效（故障熔断放行，见 FileUploadRiskGuard）
        fileUploadRiskGuard.check(ownerId, reqOssFilePo.getContentType(), reqOssFilePo.getFileSize());
        String identifier = reqOssFilePo.getIdentifier();
        log.info("初始化文件上传 - owner:{}, identifier:{}, fileName:{}", ownerId, identifier, reqOssFilePo.getFileName());
        if (!tryLockUpload(ownerId, identifier)) {
            throw new FileException(ResultCode.FILE_INITIALIZING, "上传任务正在初始化，请稍后重试 - identifier:" + identifier);
        }

        try {
            OssFilePo existingFile = findExisting(ownerId, identifier);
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
            // 初始化阶段不进入扫描状态机（扫描关闭时 initialStatusForMerge 为 PASSED，若此处写 PENDING 会永远无人推进）；
            // 未完成会话的不可消费性由 isFinish 门控保证，scanStatus 统一在合并时落定
            reqOssFilePo.setScanStatus(null);
            reqOssFilePo.setCreateTime(LocalDateTime.now());
            saveOssFileToRedis(reqOssFilePo);
            if (!tryPersist(reqOssFilePo)) {
                evictFileCache(reqOssFilePo);
                ossUtils.abortMultipartUpload(reqOssFilePo);
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "上传任务元数据保存失败");
            }
            return result;
        } finally {
            unlockUpload(ownerId, identifier);
        }
    }

    /**
     * 完成分片上传（合并）。
     * <p>
     * 幂等与并发安全依赖三层（对齐文档「完成上传幂等性」）：
     * <ol>
     *   <li>Redis 合并锁按 (owner, identifier) 串行化，避免同一文件被并发 complete 两次；</li>
     *   <li>锁外快路径 + 锁内二次确认 {@code isFinish}，把「已合并」视为成功重放而非报错，
     *       让客户端超时重试天然幂等；</li>
     *   <li>合并后基于对象真实内容复核类型，再落库并放行。</li>
     * </ol>
     *
     * @param identifier 文件 md5
     * @param ownerId    属主用户id
     * @return 文件信息（含下载地址）
     */
    @Override
    public FileVo mergeMultipartUpload(String identifier, String ownerId) {
        requireOwner(ownerId);
        OssFilePo existing = getRequiredFile(ownerId, identifier);
        // 快路径：已完成合并的请求按成功重放返回，无需加锁与重复合并
        if (BoolEnum.YES.equals(existing.getIsFinish())) {
            return buildFileVo(existing);
        }

        if (!tryLockMerge(ownerId, identifier)) {
            throw new FileException(ResultCode.FILE_INITIALIZING, "合并任务进行中，请稍后重试 - identifier:" + identifier);
        }
        try {
            OssFilePo ossFilePo = getRequiredFile(ownerId, identifier);
            // 锁内二次确认：并发窗口内可能已被其他请求合并完成
            if (BoolEnum.YES.equals(ossFilePo.getIsFinish())) {
                return buildFileVo(ossFilePo);
            }

            String path = ossUtils.mergeOssFileUpload(ossFilePo);
            enforceMergedContentType(ossFilePo);
            ossFilePo.setIsFinish(BoolEnum.YES);
            // 合并后进入扫描状态机：开启扫描则 PENDING（异步扫描通过前不可消费），否则 PASSED
            ossFilePo.setScanStatus(fileScanService.initialStatusForMerge().name());
            saveOssFileToRedis(ossFilePo);
            if (!tryPersist(ossFilePo)) {
                evictFileCache(ossFilePo);
                ossUtils.deleteObjectQuietly(ossFilePo.getBucketName(), ossFilePo.getObjectKey());
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件元数据保存失败");
            }
            // 异步投递病毒扫描（未开启扫描时为空操作）
            fileScanService.submit(ossFilePo);
            FileVo vo = fileVoMapper.toVo(ossFilePo);
            if (isServable(ossFilePo)) {
                vo.setPath(path);
            }
            return vo;
        } finally {
            unlockMerge(ownerId, identifier);
        }
    }

    /**
     * 秒传命中检查（属主维度）。
     * <p>
     * 仅当「调用者属主下存在该文件、已完成合并（通过合并后魔数校验）、扫描通过且物理对象仍在」时命中。
     * 因查找按属主收口，跨属主无法命中他人文件（秒传即租户维度去重）；未命中统一以 FILE_NOT_FOUND 返回，
     * 让调用方回退到正常上传流程。
     *
     * @param identifier 文件 md5
     * @param ownerId    属主用户id
     * @return 文件信息（含下载地址）
     */
    @Override
    public FileVo isExits(String identifier, String ownerId) {
        OssFilePo ossFilePo = findExisting(ownerId, identifier);
        if (ossFilePo != null
                && BoolEnum.YES.equals(ossFilePo.getIsFinish())
                && isServable(ossFilePo)
                && ossUtils.checkObjectExists(ossFilePo)) {
            return buildFileVo(ossFilePo);
        }
        throw new FileException(ResultCode.FILE_NOT_FOUND, "文件不存在");
    }

    @Override
    public FileVo uploadFile(String identifier, MultipartFile file, String ownerId) {
        validateUploadInput(identifier, file);
        requireOwner(ownerId);
        // 受理入口风控：FILE_UPLOAD 频控 / LIMIT_UPLOAD 处罚在此生效（故障熔断放行，见 FileUploadRiskGuard）
        fileUploadRiskGuard.check(ownerId, file.getContentType(), file.getSize());
        String originalFilename = file.getOriginalFilename();
        log.info("[文件上传] 开始上传文件 owner:{}, 文件名: {}, 文件大小: {}", ownerId, originalFilename, file.getSize());

        OssFilePo existing = findExisting(ownerId, identifier);
        if (Objects.nonNull(existing)) {
            if (BoolEnum.YES.equals(existing.getIsFinish())) {
                // 快路径仅对已完成合并的记录生效
                return buildFileVo(existing);
            }
            // 同 identifier 尚有未完成的分片会话：直传已持有完整且经 md5 校验的内容，
            // 直接取代该会话（中止并清理其记录），继续走正常上传，避免把未完成记录当成功返回
            log.info("[文件上传] 取代未完成的分片会话 owner:{}, identifier:{}", ownerId, identifier);
            cleanupExpiredUpload(existing, "superseded-by-direct-upload");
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
                    .ownerId(ownerId)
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
                    .scanStatus(fileScanService.initialStatusForMerge().name())
                    .build();

            saveOssFileToRedis(ossFilePo);
            if (!tryPersist(ossFilePo)) {
                evictFileCache(ossFilePo);
                ossUtils.deleteObjectQuietly(bucketName, objectName);
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件元数据保存失败");
            }
            fileScanService.submit(ossFilePo);
            return buildFileVo(ossFilePo);
        } catch (FileException e) {
            throw e;
        } catch (Exception e) {
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件上传失败: " + e.getMessage());
        }
    }

    @Override
    public ResponseEntity<?> downloadFile(String identifier, String range, String ownerId) {
        if (!StringUtils.hasText(identifier) || !StringUtils.hasText(ownerId)) {
            return ResponseEntity.badRequest().build();
        }
        OssFilePo ossFilePo = findExisting(ownerId, identifier);
        // 未完成合并（未经内容校验）的会话不是可下载文件，即便对象已 PUT 也视为不存在
        if (ossFilePo == null || !BoolEnum.YES.equals(ossFilePo.getIsFinish()) || !ossUtils.checkObjectExists(ossFilePo)) {
            return ResponseEntity.notFound().build();
        }
        if (!isServable(ossFilePo)) {
            // 扫描通过前（PENDING/SCANNING）或命中/失败（INFECTED/FAILED）一律禁止下载
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ossUtils.download(ossFilePo, range);
    }

    @Override
    public FileVo getFileMd5(MultipartFile file) {
        return FileVo.builder().identifier(MD5Utils.getMD5(file)).build();
    }

    private FileVo buildFileVo(OssFilePo entity) {
        FileVo vo = fileVoMapper.toVo(entity);
        // 仅在已完成合并且扫描通过（可服务）时下发下载地址，扫描态一并透出供客户端轮询
        if (BoolEnum.YES.equals(entity.getIsFinish()) && isServable(entity)) {
            vo.setPath(objectUrlResolver.resolve(entity.getBucketName(), entity.getObjectKey(), ossProperties.getPresignedUrlExpiry()));
        }
        return vo;
    }

    /**
     * 文件是否可对外消费（下载 / 秒传）：扫描状态为 PASSED 或未开启扫描（null）。
     *
     * @param ossFilePo 文件记录
     */
    private boolean isServable(OssFilePo ossFilePo) {
        return ossFilePo != null && ScanStatus.isServable(ossFilePo.getScanStatus());
    }

    /** 分片上传声明大小上限（字节），配置缺省时回退 5GB。 */
    private long maxMultipartSizeBytes() {
        DataSize configured = ossProperties.getMaxMultipartSize();
        return configured == null || configured.toBytes() <= 0 ? DEFAULT_MAX_MULTIPART_BYTES : configured.toBytes();
    }

    private void requireOwner(String ownerId) {
        if (!StringUtils.hasText(ownerId)) {
            throw new FileException(ResultCode.PARAM_ERROR, "缺少属主身份，拒绝访问");
        }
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

    /**
     * 初始化分片上传请求的参数硬校验。
     * <p>
     * 基础字段（md5/文件名/分片数）为空快速失败；同时对齐对象存储的分片上传协议约束，
     * 把「单个分片小于 5MiB」「分片数超过 1 万」「分片数与文件大小不自洽」这类必然导致
     * 后续 complete 失败的请求在初始化阶段挡下，避免创建出无法收敛的上传会话。
     *
     * @param reqOssFilePo 初始化请求
     */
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
        Integer partNum = reqOssFilePo.getPartNum();
        if (partNum == null || partNum < 1) {
            throw new FileException(ResultCode.PARAM_ERROR, "分片数量必须大于0");
        }
        if (partNum > S3_MAX_PART_COUNT) {
            throw new FileException(ResultCode.FILE_CHUNK_INVALID,
                    "分片数量超过对象存储上限（最多 " + S3_MAX_PART_COUNT + " 片）- partNum:" + partNum);
        }
        Long fileSize = reqOssFilePo.getFileSize();
        if (fileSize == null || fileSize <= 0) {
            throw new FileException(ResultCode.PARAM_ERROR, "文件大小必须大于0");
        }
        long maxSize = maxMultipartSizeBytes();
        if (fileSize > maxSize) {
            throw new FileException(ResultCode.PARAM_ERROR,
                    "文件大小超过上限 - fileSize:" + fileSize + ", max:" + maxSize);
        }
        Long partSize = reqOssFilePo.getPartSize();
        if (partSize != null && partSize <= 0) {
            throw new FileException(ResultCode.PARAM_ERROR, "分片大小必须大于0");
        }
        // 单分片走整体 PUT，不受分片大小/数量一致性约束；仅多分片场景需要满足 S3 协议约束
        if (partNum > 1) {
            if (partSize != null && partSize < S3_MIN_PART_SIZE_BYTES) {
                throw new FileException(ResultCode.FILE_CHUNK_INVALID,
                        "分片大小不得小于 5MiB（对象存储分片上传约束）- partSize:" + partSize);
            }
            if (fileSize != null && partSize != null) {
                long expectedParts = (fileSize + partSize - 1) / partSize;
                if (expectedParts != partNum) {
                    throw new FileException(ResultCode.FILE_CHUNK_INVALID,
                            "分片数量与文件大小不匹配 - fileSize:" + fileSize + ", partSize:" + partSize
                                    + ", partNum:" + partNum + ", expected:" + expectedParts);
                }
            }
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
        evictFileCache(ossFilePo);
        try {
            ossFileRepository.deleteByOwnerIdAndIdentifier(ossFilePo.getOwnerId(), ossFilePo.getIdentifier());
        } catch (Exception e) {
            log.warn("删除非法上传记录失败 - identifier:{}, error:{}", ossFilePo.getIdentifier(), e.getMessage());
        }
    }

    private OssFilePo findExisting(String ownerId, String identifier) {
        if (!StringUtils.hasText(identifier) || !StringUtils.hasText(ownerId)) {
            return null;
        }
        OssFilePo ossFilePo = Optional.ofNullable((OssFilePo) redisUtils.get(fileCacheKey(ownerId, identifier)))
                .or(() -> ossFileRepository.findByOwnerIdAndIdentifier(ownerId, identifier))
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

    private OssFilePo getRequiredFile(String ownerId, String identifier) {
        return Optional.ofNullable(findExisting(ownerId, identifier))
                .orElseThrow(() -> new FileException(ResultCode.FILE_NOT_FOUND, "文件不存在"));
    }

    private void saveOssFileToRedis(OssFilePo ossFilePo) {
        redisUtils.set(fileCacheKey(ossFilePo.getOwnerId(), ossFilePo.getIdentifier()), ossFilePo, CACHE_TTL_SECONDS);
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
            ossFileRepository.findByOwnerIdAndIdentifier(ossFilePo.getOwnerId(), ossFilePo.getIdentifier())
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
        evictFileCache(ossFilePo);
        try {
            ossFileRepository.deleteByOwnerIdAndIdentifier(ossFilePo.getOwnerId(), ossFilePo.getIdentifier());
        } catch (Exception e) {
            log.warn("删除过期分片任务记录失败 - source:{}, identifier:{}, error:{}", source, ossFilePo.getIdentifier(), e.getMessage());
        }
    }

    private boolean tryLockUpload(String ownerId, String identifier) {
        return redisUtils.setIfAbsent(uploadLockKey(ownerId, identifier), "1", UPLOAD_LOCK_SECONDS);
    }

    private void unlockUpload(String ownerId, String identifier) {
        redisUtils.del(uploadLockKey(ownerId, identifier));
    }

    private boolean tryLockMerge(String ownerId, String identifier) {
        return redisUtils.setIfAbsent(mergeLockKey(ownerId, identifier), "1", MERGE_LOCK_SECONDS);
    }

    private void unlockMerge(String ownerId, String identifier) {
        redisUtils.del(mergeLockKey(ownerId, identifier));
    }

    private void evictFileCache(OssFilePo ossFilePo) {
        redisUtils.del(fileCacheKey(ossFilePo.getOwnerId(), ossFilePo.getIdentifier()));
    }

    private String fileCacheKey(String ownerId, String identifier) {
        return FILE_CACHE_KEY_PREFIX + normalizeOwner(ownerId) + ":" + identifier;
    }

    private String uploadLockKey(String ownerId, String identifier) {
        return UPLOAD_LOCK_KEY_PREFIX + normalizeOwner(ownerId) + ":" + identifier;
    }

    private String mergeLockKey(String ownerId, String identifier) {
        return MERGE_LOCK_KEY_PREFIX + normalizeOwner(ownerId) + ":" + identifier;
    }

    private static String normalizeOwner(String ownerId) {
        return StringUtils.hasText(ownerId) ? ownerId : "-";
    }
}
