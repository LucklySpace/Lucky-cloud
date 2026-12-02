package com.xy.lucky.oss.util;

import com.amazonaws.services.s3.model.ObjectMetadata;
import com.xy.lucky.general.response.domain.ResultCode;
import com.amazonaws.services.s3.model.S3Object;
import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.client.OssTemplate;
import com.xy.lucky.oss.domain.OssFileUploadProgress;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.enums.StorageBucketEnum;
import com.xy.lucky.oss.exception.FileException;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.utils.string.StringUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * 对象存储服务统一工具类
 * <p>
 * 基于 Amazon S3 协议，支持所有 S3 兼容的对象存储服务：
 * <ul>
 *   <li>阿里云 OSS (Alibaba Cloud OSS)</li>
 *   <li>腾讯云 COS (Tencent Cloud COS)</li>
 *   <li>七牛云对象存储 (Qiniu Cloud)</li>
 *   <li>MinIO</li>
 *   <li>AWS S3</li>
 *   <li>其他 S3 兼容服务</li>
 * </ul>
 * <p>
 * 功能特性：
 * <ul>
 *   <li>分片上传：支持大文件分片上传和断点续传</li>
 *   <li>预签名 URL：生成带签名的上传/下载 URL</li>
 *   <li>断点下载：支持 Range 断点续传</li>
 *   <li>智能分桶：根据文件类型自动选择存储桶</li>
 *   <li>优雅降级：异常统一处理和日志记录</li>
 * </ul>
 *
 */
@Slf4j
@Component
public class OssUtils {

    public static final String AVATAR_BUCKET_NAME = "avatar";
    public static final String AUDIO_BUCKET_NAME = "audio";
    public static final String IMAGE_BUCKET_NAME = "image";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final int PRESIGNED_EXPIRE_DAYS = 1;
    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    @Resource
    private OssTemplate ossTemplate;

    @Resource
    private OssProperties ossProperties;

    @DubboReference(check = false, url = "${lucky.im.leaf.dubbo-url:}")
    private ImBizIdDubboService bizIdService;

    public String nextUploadId() {
        return bizIdService.nextOssUploadId();
    }

    public String nextObjectNameToken() {
        return bizIdService.nextOssObjectNameToken();
    }

    // ==================== 分片上传 ====================

    /**
     * 初始化单文件上传（返回单分片上传 URL 与 uploadId）
     * <p>
     * 适用于小文件上传，直接使用 PUT 方法上传整个文件
     *
     * @param req 上传请求参数
     * @return 上传配置信息（包含上传 URL 和 uploadId）
     */
    public FileChunkVo initUpload(OssFilePo req) {
        String bucket = getOrCreateBucketByCode(req.getFileType());
        String object = getObjectName(generatePath(), buildRandomObjectName(req.getSuffix()));
        String uploadId = nextUploadId();
        req.setObjectKey(object);
        req.setBucketName(bucket);
        req.setUploadId(uploadId);

        try {
            log.info("初始化单文件上传 bucket={} object={}", bucket, object);

            String url = presignSinglePut(req);

            return FileChunkVo.builder()
                    .uploadUrl(Map.of("1", url))
                    .uploadId(uploadId)
                    .build();
        } catch (Exception e) {
            log.error("initUpload 失败 object={} bucket={}", object, bucket, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "初始化上传失败: " + e.getMessage());
        }
    }

    /**
     * 初始化多分片上传
     * <p>
     * 适用于大文件分片上传，支持断点续传
     * <p>
     * 注意：Amazon S3 SDK 的分片上传实现较为复杂，这里简化为直接使用预签名 URL
     * 如需真正的分片上传，建议使用 MinIO SDK 或 AWS SDK 的高级 API
     *
     * @param req 上传请求参数
     * @return 分片上传配置信息
     */
    public FileChunkVo initMultiPartUpload(OssFilePo req) {
        Integer partNum = req.getPartNum();
        if (partNum == null || partNum < 1) {
            throw new FileException(ResultCode.PARAM_ERROR, "分片数量必须大于0");
        }
        String bucket = getOrCreateBucketByCode(req.getFileType());
        String object = getObjectName(generatePath(), buildRandomObjectName(req.getSuffix()));
        req.setObjectKey(object);
        req.setBucketName(bucket);

        try {
            String uploadId = ossTemplate.initiateMultipartUpload(bucket, object, req.getContentType());
            req.setUploadId(uploadId);
            log.info("初始化分片上传 bucket={} object={} partNum={}", bucket, object, partNum);

            Map<String, String> urls = new LinkedHashMap<>(partNum);

            for (int partNumber = 1; partNumber <= partNum; partNumber++) {
                String url = ossTemplate.getPresignedUploadPartUrl(bucket, object, uploadId, partNumber, putUrlExpiry());
                urls.put(String.valueOf(partNumber), url);
            }

            return FileChunkVo.builder()
                    .uploadUrl(urls)
                    .uploadId(uploadId)
                    .build();
        } catch (Exception e) {
            log.error("initMultiPartUpload 失败 object={} bucket={}", object, bucket, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "初始化分片上传失败: " + e.getMessage());
        }
    }

    /**
     * 合并分片（简化实现）
     * <p>
     * 注意：这是简化实现，真正的 S3 分片合并需要使用 completeMultipartUpload API
     * 这里假设分片已经上传为独立对象，需要将它们合并
     *
     * @param req 上传请求参数
     * @return 文件访问路径
     */
    public String mergeOssFileUpload(OssFilePo req) {
        String bucket = req.getBucketName();
        String object = req.getObjectKey();
        String uploadId = req.getUploadId();
        Integer partNum = req.getPartNum();

        try {
            log.info("开始合并分片 bucket={} object={} uploadId={}", bucket, object, uploadId);

            if (partNum == null || partNum < 1) {
                throw new FileException(ResultCode.FILE_CHUNK_INVALID, "分片信息异常");
            }

            if (partNum == 1) {
                if (!ossTemplate.doesObjectExist(bucket, object)) {
                    throw new FileException(ResultCode.FILE_NOT_COMPLETED, "文件尚未上传完成");
                }
            } else {
                List<Integer> uploadedParts = ossTemplate.listUploadedParts(bucket, object, uploadId);
                TreeMap<String, String> undone = getPendingChunkUploadUrls(req, uploadedParts);
                if (!undone.isEmpty()) {
                    throw new FileException(ResultCode.FILE_NOT_COMPLETED, "仍有分片未上传完成，剩余分片数=" + undone.size());
                }
                ossTemplate.completeMultipartUpload(bucket, object, uploadId);
            }

            verifyMergedSize(req);

            String path = getPresignedGetUrl(bucket, object);
            if (path == null) {
                throw new FileException(ResultCode.FILE_OPERATION_FAILED, "生成文件访问地址失败");
            }
            log.info("合并完成 bucket={} object={} path={}", bucket, object, path);
            return path;

        } catch (FileException e) {
            // 业务态（如 FILE_NOT_COMPLETED）原样上抛，客户端据码决定是否续传，不得折叠成通用失败
            log.warn("合并分片未完成 bucket={} object={} uploadId={} code={} reason={}",
                    bucket, object, uploadId, e.getCode(), e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("合并分片失败 bucket={} object={} uploadId={}", bucket, object, uploadId, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "合并分片失败: " + e.getMessage());
        }
    }

    /**
     * 合并后校验对象实际大小与初始化时声明的 fileSize 一致（声明缺失的历史记录跳过）。
     * 不一致说明客户端上传的内容与声明不符（截断/篡改），删除对象并拒绝。
     */
    private void verifyMergedSize(OssFilePo req) {
        Long declared = req.getFileSize();
        if (declared == null) {
            return;
        }
        long actual = ossTemplate.getObjectMetadata(req.getBucketName(), req.getObjectKey()).getContentLength();
        if (actual != declared) {
            deleteObjectQuietly(req.getBucketName(), req.getObjectKey());
            throw new FileException(ResultCode.FILE_OPERATION_FAILED,
                    "文件大小与声明不符 declared=" + declared + " actual=" + actual);
        }
    }

    /**
     * 获取分片上传进度
     * <p>
     * 查询已上传的分片，为未上传的分片生成预签名 URL
     *
     * @param req     上传请求参数
     * @param builder 上传进度构建器
     * @return 上传进度信息
     */
    public OssFileUploadProgress getMultipartUploadProgress(OssFilePo req, OssFileUploadProgress builder) {
        String bucket = req.getBucketName();
        String object = req.getObjectKey();
        String uploadId = req.getUploadId();
        Integer partNum = req.getPartNum();

        try {
            log.info("查询分片上传进度 bucket={} object={} uploadId={}", bucket, object, uploadId);
            builder.setUploadId(uploadId);

            if (partNum == null || partNum < 1) {
                throw new FileException(ResultCode.FILE_CHUNK_INVALID, "分片信息异常");
            }

            if (partNum == 1) {
                TreeMap<String, String> undone = new TreeMap<>();
                if (!ossTemplate.doesObjectExist(bucket, object)) {
                    undone.put("1", presignSinglePut(req));
                }
                builder.setUndoneChunkMap(undone);
                return builder;
            }

            List<Integer> uploadedParts = ossTemplate.listUploadedParts(bucket, object, uploadId);
            TreeMap<String, String> undone = getPendingChunkUploadUrls(req, uploadedParts);
            builder.setUndoneChunkMap(undone);
            return builder;
        } catch (Exception e) {
            log.error("获取上传进度失败 bucket={} object={} uploadId={}", bucket, object, uploadId, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "获取上传进度失败: " + e.getMessage());
        }
    }

    // ==================== Bucket 管理 ====================

    /**
     * 创建存储桶
     *
     * @param bucketName 存储桶名称
     * @return 创建的存储桶名称
     */
    public String createBucket(String bucketName) {
        try {
            if (ossTemplate.bucketExists(bucketName)) {
                return bucketName;
            }
            ossTemplate.createBucket(bucketName);
            return bucketName;
        } catch (Exception e) {
            log.error("创建桶失败 bucket={}", bucketName, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "创建桶失败: " + e.getMessage());
        }
    }

    /**
     * 检查存储桶是否存在
     *
     * @param bucketName 存储桶名称
     * @return 是否存在
     */
    public boolean bucketExists(String bucketName) {
        try {
            return ossTemplate.bucketExists(bucketName);
        } catch (Exception e) {
            log.error("检查桶是否存在失败 bucket={}", bucketName, e);
            return false;
        }
    }

    /**
     * 设置存储桶为公开访问
     *
     * @param bucketName 存储桶名称
     * @return 是否设置成功
     */
    public Boolean setBucketPublic(String bucketName) {
        try {
            return ossTemplate.setBucketPublic(bucketName);
        } catch (Exception e) {
            log.error("设置 bucket 公开失败 bucket={}", bucketName, e);
            return false;
        }
    }

    // ==================== 文件上传/下载 ====================

    /**
     * 上传文件
     *
     * @param bucketName  存储桶名称
     * @param objectName  对象名称
     * @param is          输入流
     * @param contentType 内容类型
     */
    public void uploadFile(String bucketName, String objectName, InputStream is, String contentType) {
        uploadFile(bucketName, objectName, is, contentType, -1L);
    }

    public void uploadFile(String bucketName, String objectName, InputStream is, String contentType, long contentLength) {
        try {
            ossTemplate.putObject(bucketName, objectName, is, contentType, contentLength);
            log.info("上传成功 {}/{}", bucketName, objectName);
        } catch (Exception e) {
            log.error("上传失败 {}/{}", bucketName, objectName, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "上传失败: " + e.getMessage());
        }
    }

    public void deleteObjectQuietly(String bucketName, String objectName) {
        if (StringUtils.isBlank(bucketName) || StringUtils.isBlank(objectName)) {
            return;
        }
        try {
            ossTemplate.deleteObject(bucketName, objectName);
            log.info("删除对象成功 {}/{}", bucketName, objectName);
        } catch (Exception e) {
            log.warn("删除对象失败 {}/{}", bucketName, objectName, e);
        }
    }

    /**
     * 读取对象头部字节（用于魔数类型探测），只拉取前 maxBytes 字节，避免下载完整大文件。
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @param maxBytes   最多读取的字节数
     * @return 头部字节数组（可能短于 maxBytes）
     */
    public byte[] readObjectHead(String bucketName, String objectName, int maxBytes) {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        try (S3Object s3Object = ossTemplate.getObject(bucketName, objectName);
             InputStream is = s3Object.getObjectContent()) {
            byte[] buffer = new byte[maxBytes];
            int total = 0;
            int read;
            while (total < maxBytes && (read = is.read(buffer, total, maxBytes - total)) != -1) {
                total += read;
            }
            return total == maxBytes ? buffer : Arrays.copyOf(buffer, total);
        } catch (Exception e) {
            log.error("读取对象头部失败 {}/{}", bucketName, objectName, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "读取文件内容失败: " + e.getMessage());
        }
    }

    /**
     * 全量读取对象内容并交给 {@code reader} 处理（如病毒扫描），读取完毕自动释放底层连接。
     * <p>
     * 把 S3 类型与流生命周期收敛在本工具内，向上层交付中性的「输入流 + 大小」，避免大文件读取时的连接泄漏，
     * 也让上层逻辑（扫描器）保持与对象存储解耦、便于单测。
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @param reader     内容处理器，入参为对象输入流与字节数（未知时为 -1）
     * @param <T>        处理结果类型
     * @return 处理器返回值
     */
    public <T> T readObject(String bucketName, String objectName, BiFunction<InputStream, Long, T> reader) {
        try (S3Object s3Object = ossTemplate.getObject(bucketName, objectName);
             InputStream is = s3Object.getObjectContent()) {
            long size = s3Object.getObjectMetadata() != null ? s3Object.getObjectMetadata().getContentLength() : -1L;
            return reader.apply(is, size);
        } catch (Exception e) {
            log.error("读取对象内容失败 {}/{}", bucketName, objectName, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "读取文件内容失败: " + e.getMessage());
        }
    }

    /**
     * 将对象存储的 Content-Type 锁定为服务端可信值（失败即抛出，由上层做失败关闭处理）。
     *
     * @param bucketName  存储桶名称
     * @param objectName  对象名称
     * @param contentType 目标 Content-Type
     */
    public void setObjectContentType(String bucketName, String objectName, String contentType) {
        try {
            ossTemplate.setObjectContentType(bucketName, objectName, contentType);
            log.info("锁定对象 Content-Type {}/{} -> {}", bucketName, objectName, contentType);
        } catch (Exception e) {
            log.error("锁定对象 Content-Type 失败 {}/{}", bucketName, objectName, e);
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "锁定文件类型失败: " + e.getMessage());
        }
    }

    /**
     * 支持断点续传的下载
     * <p>
     * 支持 HTTP Range 请求，实现断点续传
     *
     * @param req   文件请求参数
     * @param range Range 头（如 "bytes=0-1023"）
     * @return 文件响应
     */
    public ResponseEntity<?> download(OssFilePo req, String range) {
        String bucket = req.getBucketName();
        String object = req.getObjectKey();
        String fileName = req.getFileName();

        try {
            // 获取对象元数据
            ObjectMetadata metadata = ossTemplate.getObjectMetadata(bucket, object);
            long fileSize = metadata.getContentLength();

            RangeSpec spec = RangeSpec.parse(range, fileSize);
            boolean hasRange = spec != null;
            long start = hasRange ? spec.start() : 0L;
            long end = hasRange ? spec.end() : fileSize - 1;

            HttpHeaders headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.builder("attachment")
                    .filename(fileName, StandardCharsets.UTF_8)
                    .build());
            headers.add(HttpHeaders.ACCEPT_RANGES, "bytes");
            headers.add(HttpHeaders.CONTENT_TYPE, metadata.getContentType());
            long length = Math.max(0L, end - start + 1L);
            headers.setContentLength(length);
            if (hasRange) {
                headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + fileSize);
            }
            HttpStatus status = hasRange ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK;
            if (length == 0) {
                // 空对象：无需向对象存储发起读取
                return ResponseEntity.status(status).headers(headers).body(new InputStreamResource(InputStream.nullInputStream()));
            }

            // 服务端 Range 读取，只拉取目标区间；流交给响应体后由容器在写完时关闭
            S3Object s3Object = hasRange
                    ? ossTemplate.getObject(bucket, object, start, end)
                    : ossTemplate.getObject(bucket, object);
            try {
                InputStream is = new LimitedInputStream(s3Object.getObjectContent(), length);
                return ResponseEntity.status(status).headers(headers).body(new InputStreamResource(is));
            } catch (RuntimeException e) {
                closeQuietly(s3Object);
                throw e;
            }

        } catch (IllegalArgumentException iae) {
            log.warn("下载参数非法 bucket={} object={} range={} reason={}", bucket, object, range, iae.getMessage());
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE).build();
        } catch (Exception e) {
            log.error("下载异常 bucket={} object={} range={}", bucket, object, range, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // ==================== URL 生成 ====================

    /**
     * 生成对象访问路径（带过期签名）
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @return 预签名 URL
     */
    public String getPresignedGetUrl(String bucketName, String objectName) {
        try {
            return ossTemplate.getPresignedUrl(bucketName, objectName, ossProperties.getPresignedUrlExpiry());
        } catch (Exception e) {
            log.error("生成文件路径失败 bucket={} object={}", bucketName, objectName, e);
            return null;
        }
    }

    /**
     * 获取对象公开访问路径（带签名）
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @param expires  过期时间
     * @return 签名 URL
     */
    public String getPresignedUrl(String bucketName, String objectName, Integer expires) {
        return ossTemplate.getPresignedUrl(bucketName, objectName, expires);
    }

    /**
     * 生成对象上传（PUT）预签名 URL。
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @param expires    过期时间（秒），非正数回退 {@code presignedPutExpiry}
     * @return 预签名 PUT URL
     */
    public String getPresignedPutUrl(String bucketName, String objectName, Integer expires) {
        int ttl = expires == null || expires <= 0 ? putUrlExpiry() : expires;
        return ossTemplate.getPresignedPutUrl(bucketName, objectName, ttl);
    }

    /**
     * 单文件（partNum=1）PUT 预签名：短 TTL；开启 {@code sign-put-content-md5} 时把 identifier（内容 md5 hex）
     * 转 base64 作为 Content-MD5 签入，让对象存储在服务端强制校验 body 摘要，把 identifier 与内容绑定。
     * 不签 Content-Type：真实类型由合并后魔数探测并锁定，避免客户端未显式发送该头导致签名不匹配。
     */
    private String presignSinglePut(OssFilePo req) {
        String contentMd5 = Boolean.TRUE.equals(ossProperties.getSignPutContentMd5())
                ? md5HexToBase64(req.getIdentifier())
                : null;
        return ossTemplate.getPresignedPutUrl(req.getBucketName(), req.getObjectKey(), putUrlExpiry(), null, contentMd5);
    }

    /** 上传方向预签名有效期（秒）：独立于 7 天的 GET 过期，见 {@link OssProperties#getPresignedPutExpiry()}。 */
    private int putUrlExpiry() {
        Integer expiry = ossProperties.getPresignedPutExpiry();
        return expiry == null || expiry <= 0 ? 15 * 60 : expiry;
    }

    /**
     * 32 位 md5 hex → S3 Content-MD5 要求的 base64；非法 hex（长度/字符不符）返回 null，即不签入。
     */
    static String md5HexToBase64(String md5Hex) {
        if (md5Hex == null || md5Hex.length() != 32) {
            return null;
        }
        try {
            return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(md5Hex));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void closeQuietly(S3Object s3Object) {
        if (s3Object == null) {
            return;
        }
        try {
            s3Object.close();
        } catch (Exception ignore) {
            // 尽力释放连接
        }
    }

    /**
     * 中止未完成的上传会话：多分片调用 AbortMultipartUpload 释放已上传分片；
     * 单分片（整体 PUT）没有会话可中止，但对象可能已 PUT 成功，需删除以免残留孤儿对象。
     */
    public void abortMultipartUpload(OssFilePo req) {
        if (req == null || req.getPartNum() == null || req.getPartNum() < 1) {
            return;
        }
        String bucket = req.getBucketName();
        String object = req.getObjectKey();
        if (req.getPartNum() == 1) {
            deleteObjectQuietly(bucket, object);
            return;
        }
        String uploadId = req.getUploadId();
        if (StringUtils.isBlank(bucket) || StringUtils.isBlank(object) || StringUtils.isBlank(uploadId)) {
            return;
        }
        try {
            ossTemplate.abortMultipartUpload(bucket, object, uploadId);
        } catch (Exception e) {
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "取消分片上传失败: " + e.getMessage());
        }
    }

    private TreeMap<String, String> getPendingChunkUploadUrls(OssFilePo req, List<Integer> uploadedParts) {
        String bucket = req.getBucketName();
        String object = req.getObjectKey();
        int partNum = req.getPartNum();
        Set<Integer> uploadedPartSet = uploadedParts == null ? Set.of() : uploadedParts.stream().collect(Collectors.toSet());
        TreeMap<String, String> undone = new TreeMap<>();
        for (int partNumber = 1; partNumber <= partNum; partNumber++) {
            if (!uploadedPartSet.contains(partNumber)) {
                String url = ossTemplate.getPresignedUploadPartUrl(bucket, object, req.getUploadId(), partNumber, putUrlExpiry());
                undone.put(String.valueOf(partNumber), url);
            }
        }
        return undone;
    }

    // ==================== 工具方法 ====================

    /**
     * 构造对象全路径（path 可带或不带结尾 '/'）
     *
     * @param path     路径
     * @param filename 文件名
     * @return 对象名称
     */
    public String getObjectName(String path, String filename) {
        if (StringUtils.isBlank(path)) {
            return filename;
        }
        return StringUtils.endWith(path, StringUtils.C_SLASH) ? path + filename : path + StringUtils.C_SLASH + filename;
    }

    /**
     * 生成服务端随机对象名（不使用客户端文件名，避免路径穿越与可预测键）。
     *
     * @param suffix 校验后的文件后缀（不含 "."，可为空）
     * @return {token}.{suffix} 形式的随机对象名
     */
    private String buildRandomObjectName(String suffix) {
        String token = nextObjectNameToken();
        return StringUtils.isBlank(suffix) ? token : token + "." + suffix;
    }

    /**
     * 生成日期路径：yyyy/MM/dd/
     *
     * @return 日期路径
     */
    public String generatePath() {
        return LocalDate.now().format(DATE_FORMATTER) + "/";
    }

    private static final class LimitedInputStream extends FilterInputStream {
        private long remaining;

        private LimitedInputStream(InputStream in, long limit) {
            super(in);
            this.remaining = Math.max(0L, limit);
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int value = super.read();
            if (value >= 0) {
                remaining--;
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int read = super.read(b, off, (int) Math.min(len, remaining));
            if (read > 0) {
                remaining -= read;
            }
            return read;
        }
    }

    /**
     * 检查对象是否存在
     *
     * @param file 文件信息
     * @return 是否存在
     */
    public boolean checkObjectExists(OssFilePo file) {
        try {
            return ossTemplate.doesObjectExist(file.getBucketName(), file.getObjectKey());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 根据文件名选择或创建存储桶
     * <p>
     * 存储桶命名规则：{year}-{code}
     *
     * @param fileName 文件名
     * @return 存储桶名称
     */
    public String getOrCreateBucketByFileName(String fileName) {
        String year = String.valueOf(LocalDate.now().getYear());
        if (StringUtils.isBlank(fileName)) {
            return createBucket(year + "-" + StorageBucketEnum.OTHER.getCode());
        }

        String code = StorageBucketEnum.getBucketCodeByFilename(fileName);
        if (code == null) {
            code = StorageBucketEnum.OTHER.getCode();
        }

        // 特殊处理 avatar/thumbnail
        if ("thumbnail".equals(code)) {
            String bucket = createBucket(year + "-" + code);
            setBucketPublic(bucket);
            return bucket;
        }

        // code 可能为 mime 类型（包含 '/'), 优先取主类型
        if (code.contains("/")) {
            String main = code.substring(0, code.indexOf('/'));
            if (StorageBucketEnum.fromCode(main) != null) {
                return createBucket(year + "-" + main);
            }
        }

        return createBucket(year + "-" + code.toLowerCase());
    }

    /**
     * 根据桶编码选择或创建存储桶。
     *
     * @param bucketCode 桶编码
     * @return 存储桶名称
     */
    public String getOrCreateBucketByCode(String bucketCode) {
        String year = String.valueOf(LocalDate.now().getYear());
        String code = StringUtils.isBlank(bucketCode) ? StorageBucketEnum.OTHER.getCode() : bucketCode.trim().toLowerCase();
        if ("thumbnail".equals(code)) {
            String bucket = createBucket(year + "-" + code);
            setBucketPublic(bucket);
            return bucket;
        }
        return createBucket(year + "-" + code);
    }

    /**
     * 创建头像存储桶
     * <p>
     * 存储桶命名规则：{year}-avatar
     *
     * @return 存储桶名称
     */
    public String getOrCreateBucketByAvatar() {

        String bucket = createBucket(LocalDate.now().getYear() + "-" + LocalDate.now().getMonthValue() + "-" + AVATAR_BUCKET_NAME);

        return bucket;
    }

    /**
     * 创建语音存储桶
     * <p>
     * 存储桶命名规则：{year}-{month}-audio
     *
     * @return 存储桶名称
     */
    public String getOrCreateBucketByAudio() {

        return createBucket(LocalDate.now().getYear() + "-" + LocalDate.now().getMonthValue() + "-" + AUDIO_BUCKET_NAME);
    }

    /**
     * 创建图片存储桶
     * <p>
     * 存储桶命名规则：{year}-{month}-image
     *
     * @return 存储桶名称
     */
    public String getOrCreateBucketByImage() {

        return createBucket(LocalDate.now().getYear() + "-" + LocalDate.now().getMonthValue() + "-" + IMAGE_BUCKET_NAME);
    }

    /**
     * 获取文件后缀
     *
     * @param fileName 文件名
     * @return 文件后缀
     */
    public String getFileSuffix(String fileName) {
        if (StringUtils.isBlank(fileName)) {
            return null;
        }
        int index = fileName.lastIndexOf(".");
        return index > 0 ? fileName.substring(index + 1) : null;
    }
}
