package com.xy.lucky.oss.client;

import com.amazonaws.AmazonServiceException;
import com.amazonaws.HttpMethod;
import com.amazonaws.SdkClientException;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.net.URL;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 基于 Amazon S3 SDK 的对象存储实现
 * <p>
 * 特点：
 * - 统一异常：捕获并转换 SDK 异常为业务异常
 * - 兼容模式：支持 path-style 与虚拟域名两种访问样式
 * - 预签名：提供 GET/PUT 预签名 URL 生成
 * - 元数据：支持对象元数据读取
 */
@Slf4j
@RequiredArgsConstructor
public class OssTemplateImpl implements OssTemplate {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";
    private final AmazonS3 amazonS3;
    private final OssProperties ossProperties;
    private final Map<String, Long> bucketExistsCache = new ConcurrentHashMap<>();

    @Override
    public OssTemplate select(String providerName) {
        return this;
    }

    @Override
    public void createBucket(String bucketName) {
        validateBucketName(bucketName);
        try {
            if (!isBucketCached(bucketName) && !amazonS3.doesBucketExistV2(bucketName)) {
                amazonS3.createBucket(bucketName);
                log.info("创建存储桶成功: {}", bucketName);
            }
            cacheBucket(bucketName);
        } catch (AmazonServiceException e) {
            throw new OssException("创建存储桶失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean bucketExists(String bucketName) {
        validateBucketName(bucketName);
        try {
            if (isBucketCached(bucketName)) {
                return true;
            }
            boolean exists = amazonS3.doesBucketExistV2(bucketName);
            if (exists) {
                cacheBucket(bucketName);
            }
            return exists;
        } catch (AmazonServiceException e) {
            return false;
        }
    }

    @Override
    public List<Bucket> listBuckets() {
        try {
            return amazonS3.listBuckets();
        } catch (AmazonServiceException e) {
            throw new OssException("获取存储桶列表失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteBucket(String bucketName) {
        validateBucketName(bucketName);
        try {
            amazonS3.deleteBucket(bucketName);
        } catch (AmazonServiceException e) {
            throw new OssException("删除存储桶失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean setBucketPublic(String bucketName) {
        validateBucketName(bucketName);
        try {
            // 「公开」仅指匿名可读（CDN 回源 / 直链），绝不能开放匿名写入与删除
            String policy = "{\"Version\":\"2012-10-17\","
                    + "\"Statement\":["
                    + "{\"Effect\":\"Allow\","
                    + "\"Principal\":{\"AWS\":[\"*\"]},"
                    + "\"Action\":[\"s3:GetObject\"],"
                    + "\"Resource\":[\"arn:aws:s3:::" + bucketName + "/*\"]}"
                    + "]}";
            amazonS3.setBucketPolicy(bucketName, policy);
            return true;
        } catch (AmazonServiceException e) {
            return false;
        }
    }

    @Override
    public void putObject(String bucketName, String objectName, InputStream stream, String contentType) throws Exception {
        putObject(bucketName, objectName, stream, contentType, -1L);
    }

    @Override
    public void putObject(String bucketName, String objectName, InputStream stream, String contentType, long contentLength) throws Exception {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(contentType)) {
            contentType = DEFAULT_CONTENT_TYPE;
        }
        if (stream == null) {
            throw new IllegalArgumentException("文件流不能为空");
        }
        try {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(contentType);
            if (contentLength >= 0) {
                metadata.setContentLength(contentLength);
            }
            amazonS3.putObject(bucketName, objectName, stream, metadata);
        } catch (AmazonServiceException e) {
            throw new OssException("上传对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void putObject(String bucketName, String objectName, InputStream stream) throws Exception {
        putObject(bucketName, objectName, stream, DEFAULT_CONTENT_TYPE);
    }

    @Override
    public S3Object getObject(String bucketName, String objectName) {
        validateBucketAndObject(bucketName, objectName);
        try {
            return amazonS3.getObject(bucketName, objectName);
        } catch (AmazonServiceException e) {
            throw new OssException("获取对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public S3Object getObject(String bucketName, String objectName, long start, long end) {
        validateBucketAndObject(bucketName, objectName);
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("非法字节区间: [" + start + ", " + end + "]");
        }
        try {
            GetObjectRequest request = new GetObjectRequest(bucketName, objectName).withRange(start, end);
            return amazonS3.getObject(request);
        } catch (AmazonServiceException e) {
            throw new OssException("获取对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteObject(String bucketName, String objectName) throws Exception {
        validateBucketAndObject(bucketName, objectName);
        try {
            amazonS3.deleteObject(bucketName, objectName);
        } catch (AmazonServiceException e) {
            throw new OssException("删除对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public int deleteObjects(String bucketName, List<String> objectNames) {
        if (objectNames == null || objectNames.isEmpty()) {
            return 0;
        }
        validateBucketName(bucketName);
        try {
            List<DeleteObjectsRequest.KeyVersion> keysToDelete = objectNames.stream()
                    .map(DeleteObjectsRequest.KeyVersion::new)
                    .collect(Collectors.toList());
            DeleteObjectsRequest request = new DeleteObjectsRequest(bucketName)
                    .withKeys(keysToDelete)
                    .withQuiet(false);
            DeleteObjectsResult result = amazonS3.deleteObjects(request);
            return result.getDeletedObjects().size();
        } catch (AmazonServiceException e) {
            throw new OssException("批量删除对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void copyObject(String sourceBucket, String sourceObjectName, String targetBucket, String targetObjectName) throws Exception {
        validateBucketAndObject(sourceBucket, sourceObjectName);
        validateBucketAndObject(targetBucket, targetObjectName);
        try {
            CopyObjectRequest request = new CopyObjectRequest(sourceBucket, sourceObjectName, targetBucket, targetObjectName);
            amazonS3.copyObject(request);
        } catch (AmazonServiceException e) {
            throw new OssException("复制对象失败: " + e.getMessage(), e);
        }
    }

    @Override
    public List<S3ObjectSummary> listObjects(String bucketName, String prefix, boolean recursive) {
        validateBucketName(bucketName);
        try {
            ListObjectsV2Request request = new ListObjectsV2Request()
                    .withBucketName(bucketName)
                    .withPrefix(prefix)
                    .withMaxKeys(1000);
            if (!recursive) {
                request.setDelimiter("/");
            }
            ListObjectsV2Result result = amazonS3.listObjectsV2(request);
            return result.getObjectSummaries();
        } catch (AmazonServiceException e) {
            throw new OssException("查询对象列表失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean doesObjectExist(String bucketName, String objectName) {
        validateBucketAndObject(bucketName, objectName);
        try {
            return amazonS3.doesObjectExist(bucketName, objectName);
        } catch (AmazonServiceException e) {
            return false;
        }
    }

    @Override
    public String getPresignedUrl(String bucketName, String objectName, int expires) {
        validateBucketAndObject(bucketName, objectName);
        if (expires <= 0) {
            expires = ossProperties.getPresignedUrlExpiry();
        }
        try {
            Date expiration = calculateExpiration(expires);
            URL url = amazonS3.generatePresignedUrl(bucketName, objectName, expiration);
            return url.toString();
        } catch (SdkClientException e) {
            throw new OssException("生成预签名 URL 失败", e);
        }
    }

    @Override
    public String getPresignedPutUrl(String bucketName, String objectName, int expires) {
        return getPresignedPutUrl(bucketName, objectName, expires, null, null);
    }

    @Override
    public String getPresignedPutUrl(String bucketName, String objectName, int expires, String contentType, String contentMd5) {
        validateBucketAndObject(bucketName, objectName);
        if (expires <= 0) {
            expires = ossProperties.getPresignedUrlExpiry();
        }
        try {
            Date expiration = calculateExpiration(expires);
            GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(bucketName, objectName)
                    .withMethod(HttpMethod.PUT)
                    .withExpiration(expiration);
            if (StringUtils.hasText(contentType)) {
                request.withContentType(contentType);
            }
            if (StringUtils.hasText(contentMd5)) {
                request.withContentMd5(contentMd5);
            }
            URL url = amazonS3.generatePresignedUrl(request);
            return url.toString();
        } catch (SdkClientException e) {
            throw new OssException("生成预签名 PUT URL 失败", e);
        }
    }

    @Override
    public String getPresignedPutUrl(String bucketName, String objectName) {
        validateBucketAndObject(bucketName, objectName);
        String endpoint = ossProperties.getEndpoint();
        if (Boolean.TRUE.equals(ossProperties.getPathStyleAccess())) {
            return String.format("%s/%s/%s", endpoint, bucketName, objectName);
        } else {
            return String.format("%s.%s/%s", bucketName, endpoint, objectName);
        }
    }

    @Override
    public String initiateMultipartUpload(String bucketName, String objectName, String contentType) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(contentType)) {
            contentType = DEFAULT_CONTENT_TYPE;
        }
        try {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(contentType);
            InitiateMultipartUploadRequest request = new InitiateMultipartUploadRequest(bucketName, objectName, metadata);
            InitiateMultipartUploadResult result = amazonS3.initiateMultipartUpload(request);
            return result.getUploadId();
        } catch (AmazonServiceException e) {
            throw new OssException("初始化分片上传失败: " + e.getMessage(), e);
        }
    }

    @Override
    public String getPresignedUploadPartUrl(String bucketName, String objectName, String uploadId, int partNumber, int expires) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(uploadId)) {
            throw new IllegalArgumentException("uploadId不能为空");
        }
        if (partNumber < 1) {
            throw new IllegalArgumentException("partNumber必须大于0");
        }
        if (expires <= 0) {
            expires = ossProperties.getPresignedUrlExpiry();
        }
        try {
            Date expiration = calculateExpiration(expires);
            GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(bucketName, objectName)
                    .withMethod(HttpMethod.PUT)
                    .withExpiration(expiration);
            request.addRequestParameter("uploadId", uploadId);
            request.addRequestParameter("partNumber", String.valueOf(partNumber));
            URL url = amazonS3.generatePresignedUrl(request);
            return url.toString();
        } catch (SdkClientException e) {
            throw new OssException("生成分片上传 URL 失败", e);
        }
    }

    @Override
    public List<Integer> listUploadedParts(String bucketName, String objectName, String uploadId) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(uploadId)) {
            throw new IllegalArgumentException("uploadId不能为空");
        }
        try {
            ListPartsRequest request = new ListPartsRequest(bucketName, objectName, uploadId);
            PartListing listing;
            java.util.ArrayList<Integer> partNumbers = new java.util.ArrayList<>();
            do {
                listing = amazonS3.listParts(request);
                if (listing.getParts() != null) {
                    listing.getParts().forEach(part -> partNumbers.add(part.getPartNumber()));
                }
                request.setPartNumberMarker(listing.getNextPartNumberMarker());
            } while (listing.isTruncated());
            partNumbers.sort(Comparator.naturalOrder());
            return partNumbers;
        } catch (AmazonServiceException e) {
            throw new OssException("查询已上传分片失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void completeMultipartUpload(String bucketName, String objectName, String uploadId) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(uploadId)) {
            throw new IllegalArgumentException("uploadId不能为空");
        }
        try {
            ListPartsRequest request = new ListPartsRequest(bucketName, objectName, uploadId);
            PartListing listing;
            java.util.ArrayList<PartETag> partETags = new java.util.ArrayList<>();
            do {
                listing = amazonS3.listParts(request);
                if (listing.getParts() != null) {
                    listing.getParts().forEach(part -> partETags.add(new PartETag(part.getPartNumber(), part.getETag())));
                }
                request.setPartNumberMarker(listing.getNextPartNumberMarker());
            } while (listing.isTruncated());
            if (partETags.isEmpty()) {
                throw new OssException("无可合并分片");
            }
            partETags.sort(Comparator.comparingInt(PartETag::getPartNumber));
            CompleteMultipartUploadRequest completeRequest = new CompleteMultipartUploadRequest(bucketName, objectName, uploadId, partETags);
            amazonS3.completeMultipartUpload(completeRequest);
        } catch (AmazonServiceException e) {
            throw new OssException("合并分片失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void abortMultipartUpload(String bucketName, String objectName, String uploadId) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(uploadId)) {
            return;
        }
        try {
            AbortMultipartUploadRequest request = new AbortMultipartUploadRequest(bucketName, objectName, uploadId);
            amazonS3.abortMultipartUpload(request);
        } catch (AmazonServiceException e) {
            throw new OssException("取消分片上传失败: " + e.getMessage(), e);
        }
    }

    @Override
    public ObjectMetadata getObjectMetadata(String bucketName, String objectName) {
        validateBucketAndObject(bucketName, objectName);
        try {
            return amazonS3.getObjectMetadata(bucketName, objectName);
        } catch (AmazonServiceException e) {
            throw new OssException("获取对象元数据失败: " + e.getMessage(), e);
        }
    }

    private static final long SIMPLE_COPY_MAX_BYTES = 5L * 1024 * 1024 * 1024; // S3 单次 CopyObject 上限 5GB
    private static final long COPY_PART_SIZE_BYTES = 512L * 1024 * 1024;       // 大对象分片拷贝的分片大小 512MB

    @Override
    public void setObjectContentType(String bucketName, String objectName, String contentType) {
        validateBucketAndObject(bucketName, objectName);
        if (!StringUtils.hasText(contentType)) {
            contentType = DEFAULT_CONTENT_TYPE;
        }
        try {
            ObjectMetadata source = amazonS3.getObjectMetadata(bucketName, objectName);
            ObjectMetadata metadata = source.clone();
            metadata.setContentType(contentType);
            long size = source.getContentLength();
            if (size < SIMPLE_COPY_MAX_BYTES) {
                // 同桶同键拷贝并携带新元数据，S3 自动使用 REPLACE 指令重写 Content-Type，无需下载对象内容
                CopyObjectRequest request = new CopyObjectRequest(bucketName, objectName, bucketName, objectName)
                        .withNewObjectMetadata(metadata);
                amazonS3.copyObject(request);
            } else {
                // 超过 5GB 无法单次 CopyObject，改用分片拷贝重写元数据，避免大文件合并失败
                multipartCopyReplacingMetadata(bucketName, objectName, metadata, size);
            }
        } catch (AmazonServiceException e) {
            throw new OssException("重写对象 Content-Type 失败: " + e.getMessage(), e);
        }
    }

    private void multipartCopyReplacingMetadata(String bucketName, String objectName, ObjectMetadata metadata, long size) {
        InitiateMultipartUploadRequest initRequest =
                new InitiateMultipartUploadRequest(bucketName, objectName, metadata);
        String uploadId = amazonS3.initiateMultipartUpload(initRequest).getUploadId();
        try {
            List<PartETag> partETags = new ArrayList<>();
            long position = 0;
            int partNumber = 1;
            while (position < size) {
                long lastByte = Math.min(position + COPY_PART_SIZE_BYTES - 1, size - 1);
                CopyPartRequest copyPartRequest = new CopyPartRequest()
                        .withSourceBucketName(bucketName)
                        .withSourceKey(objectName)
                        .withDestinationBucketName(bucketName)
                        .withDestinationKey(objectName)
                        .withUploadId(uploadId)
                        .withFirstByte(position)
                        .withLastByte(lastByte)
                        .withPartNumber(partNumber);
                CopyPartResult copyPartResult = amazonS3.copyPart(copyPartRequest);
                partETags.add(new PartETag(partNumber, copyPartResult.getETag()));
                position += COPY_PART_SIZE_BYTES;
                partNumber++;
            }
            amazonS3.completeMultipartUpload(
                    new CompleteMultipartUploadRequest(bucketName, objectName, uploadId, partETags));
        } catch (RuntimeException e) {
            amazonS3.abortMultipartUpload(new AbortMultipartUploadRequest(bucketName, objectName, uploadId));
            throw e;
        }
    }

    private Date calculateExpiration(int seconds) {
        Calendar calendar = new GregorianCalendar();
        calendar.add(Calendar.SECOND, seconds);
        return calendar.getTime();
    }

    private void validateBucketName(String bucketName) {
        if (!StringUtils.hasText(bucketName)) {
            throw new IllegalArgumentException("存储桶名称不能为空");
        }
    }

    private void validateBucketAndObject(String bucketName, String objectName) {
        validateBucketName(bucketName);
        if (!StringUtils.hasText(objectName)) {
            throw new IllegalArgumentException("对象名称不能为空");
        }
    }

    private boolean isBucketCached(String bucketName) {
        Long expireAt = bucketExistsCache.get(bucketName);
        if (expireAt == null) {
            return false;
        }
        if (expireAt > System.currentTimeMillis()) {
            return true;
        }
        bucketExistsCache.remove(bucketName, expireAt);
        return false;
    }

    private void cacheBucket(String bucketName) {
        int seconds = Optional.ofNullable(ossProperties.getBucketCacheSeconds()).orElse(300);
        if (seconds > 0) {
            bucketExistsCache.put(bucketName, System.currentTimeMillis() + seconds * 1000L);
        }
    }

    public static class OssException extends RuntimeException {
        public OssException(String message) {
            super(message);
        }

        public OssException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
