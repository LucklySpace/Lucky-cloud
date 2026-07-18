package com.xy.lucky.system.function.media.service;

import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.oss.client.OssTemplate;
import com.xy.lucky.system.function.media.dto.StoredObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * im-system 统一对象存储服务（S3 兼容），封装 {@link OssTemplate} 的常用能力，供后台各处上传复用。
 * <p>
 * 对标 im-oss 的用法：桶取自 {@code lucky.im.oss.bucketName}，对象键按业务前缀 + 随机名组织
 * （如 {@code sticker/{packId}/items/{uuid}.png}）；桶首用即确保存在并置为公开读，返回<b>稳定公网 URL</b>
 * （而非会过期的预签名 URL），也保留 {@link #presignedUrl} 供私有读场景使用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OssStorageService {

    private final OssTemplate ossTemplate;
    private final OssProperties ossProperties;

    @Value("${lucky.im.system.upload.public-base-url:}")
    private String publicBaseUrl;

    /** 已确保（存在 + 公开）过的桶，避免每次上传都探测。 */
    private final Set<String> ensuredBuckets = ConcurrentHashMap.newKeySet();

    public String bucket() {
        String bucket = ossProperties.getBucketName();
        if (!StringUtils.hasText(bucket)) {
            throw new IllegalStateException("未配置对象存储桶（lucky.im.oss.bucketName）");
        }
        return bucket;
    }

    public StoredObject upload(MultipartFile file, String keyPrefix) {
        return upload(file, keyPrefix, null);
    }

    /**
     * 上传文件到指定业务前缀下，返回写入结果（桶 / 对象键 / 稳定 URL / 内容类型 / 大小）。
     * <p>
     * {@code identifier}（内容哈希，如前端 SHA-256）非空且合法时作为对象名——相同内容得到相同对象键，
     * 重复上传会覆盖同一对象（幂等去重），URL 也保持一致；缺省则用随机名。
     */
    public StoredObject upload(MultipartFile file, String keyPrefix, String identifier) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        String bucket = bucket();
        ensureBucket(bucket);

        String objectKey = joinKey(keyPrefix, objectName(file, identifier));
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        // 读入内存再上传：MultipartFile 的原始流 mark/reset 缓冲不足，SigV4 签名后无法 reset
        // （报 "Unable to reset stream"）。ByteArrayInputStream 支持全量 mark/reset。后台文件较小，可接受。
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            throw new IllegalStateException("读取上传文件失败：" + e.getMessage(), e);
        }
        try (InputStream in = new ByteArrayInputStream(bytes)) {
            ossTemplate.putObject(bucket, objectKey, in, contentType, bytes.length);
        } catch (Exception e) {
            log.error("对象上传失败: bucket={}, key={}", bucket, objectKey, e);
            throw new IllegalStateException("文件上传失败：" + e.getMessage(), e);
        }
        return new StoredObject(bucket, objectKey, publicUrl(bucket, objectKey), contentType, bytes.length);
    }

    /** 生成临时预签名读地址（私有桶场景）。 */
    public String presignedUrl(String bucket, String objectKey, int expireSeconds) {
        return ossTemplate.getPresignedUrl(bucket, objectKey, expireSeconds);
    }

    /** 删除对象（尽力而为，失败仅告警）。 */
    public void deleteQuietly(String bucket, String objectKey) {
        if (!StringUtils.hasText(bucket) || !StringUtils.hasText(objectKey)) {
            return;
        }
        try {
            ossTemplate.deleteObject(bucket, objectKey);
        } catch (Exception e) {
            log.warn("删除对象失败: bucket={}, key={}", bucket, objectKey, e);
        }
    }

    public String publicUrl(String bucket, String objectKey) {
        String base = StringUtils.hasText(publicBaseUrl) ? publicBaseUrl.replaceAll("/+$", "") : "";
        return base + "/" + bucket + "/" + objectKey;
    }

    private void ensureBucket(String bucket) {
        if (ensuredBuckets.contains(bucket)) {
            return;
        }
        try {
            if (!ossTemplate.bucketExists(bucket)) {
                ossTemplate.createBucket(bucket);
            }
            // 后台图片需公网可读，返回稳定地址
            ossTemplate.setBucketPublic(bucket);
        } catch (Exception e) {
            log.warn("确保存储桶可用/公开失败（继续尝试上传）: {}", bucket, e);
        }
        ensuredBuckets.add(bucket);
    }

    private String objectName(MultipartFile file, String identifier) {
        String ext = extension(file);
        // 内容哈希优先（幂等去重），否则随机
        String base = StringUtils.hasText(identifier) && identifier.matches("[a-fA-F0-9]{16,128}")
                ? identifier.toLowerCase(Locale.ROOT)
                : UUID.randomUUID().toString().replace("-", "");
        return ext.isEmpty() ? base : base + "." + ext;
    }

    private String extension(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (StringUtils.hasText(name) && name.contains(".")) {
            String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            if (ext.matches("[a-z0-9]{1,8}")) {
                return ext;
            }
        }
        String contentType = file.getContentType();
        if (contentType != null && contentType.startsWith("image/")) {
            return contentType.substring("image/".length());
        }
        return "";
    }

    private String joinKey(String prefix, String name) {
        String p = prefix == null ? "" : prefix.replaceAll("^/+|/+$", "");
        return p.isEmpty() ? name : p + "/" + name;
    }
}
