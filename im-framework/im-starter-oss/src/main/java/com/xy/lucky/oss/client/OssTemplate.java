package com.xy.lucky.oss.client;

import com.amazonaws.services.s3.model.Bucket;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectSummary;

import java.io.InputStream;
import java.util.List;

/**
 * 对象存储统一接口（S3 兼容）
 * <p>
 * 屏蔽不同云厂商差异，统一提供 Bucket 与 Object 常用操作，
 * 适配所有 S3 协议兼容的对象存储服务：
 * 阿里云 OSS、腾讯云 COS、七牛云、MinIO、AWS S3 等。
 * <p>
 * 设计原则：
 * - 接口抽象：便于替换实现与扩展能力
 * - 统一规范：方法命名与语义保持一致
 * - 简洁易用：覆盖 80% 以上常见业务场景
 */
public interface OssTemplate {

    OssTemplate select(String providerName);

    void createBucket(String bucketName);

    boolean bucketExists(String bucketName);

    List<Bucket> listBuckets();

    void deleteBucket(String bucketName);

    boolean setBucketPublic(String bucketName);

    void putObject(String bucketName, String objectName, InputStream stream, String contentType) throws Exception;

    void putObject(String bucketName, String objectName, InputStream stream, String contentType, long contentLength) throws Exception;

    void putObject(String bucketName, String objectName, InputStream stream) throws Exception;

    S3Object getObject(String bucketName, String objectName);

    /**
     * 按字节区间读取对象（服务端 Range，闭区间 [start, end]），避免全量下载后再跳过。
     * 调用方负责关闭返回的 {@link S3Object}。
     *
     * @param bucketName 存储桶名称
     * @param objectName 对象名称
     * @param start      起始字节（含）
     * @param end        结束字节（含）
     */
    S3Object getObject(String bucketName, String objectName, long start, long end);

    void deleteObject(String bucketName, String objectName) throws Exception;

    int deleteObjects(String bucketName, List<String> objectNames);

    void copyObject(String sourceBucket, String sourceObjectName, String targetBucket, String targetObjectName) throws Exception;

    List<S3ObjectSummary> listObjects(String bucketName, String prefix, boolean recursive);

    boolean doesObjectExist(String bucketName, String objectName);

    String getPresignedUrl(String bucketName, String objectName, int expires);

    String getPresignedPutUrl(String bucketName, String objectName, int expires);

    /**
     * 生成 PUT 预签名 URL，并可选把 Content-Type / Content-MD5 签入签名。
     * <p>
     * 签入后客户端 PUT 时必须携带同值请求头，否则签名校验失败；其中 Content-MD5 会让对象存储
     * 在服务端强制校验 body 摘要，把「声明的 md5」与「真实内容」绑定。
     *
     * @param bucketName  存储桶名称
     * @param objectName  对象名称
     * @param expires     有效期（秒），非正数回退默认值
     * @param contentType 签入的 Content-Type（可空=不签）
     * @param contentMd5  签入的 Content-MD5（base64，可空=不签）
     */
    String getPresignedPutUrl(String bucketName, String objectName, int expires, String contentType, String contentMd5);

    String getPresignedPutUrl(String bucketName, String objectName);

    String initiateMultipartUpload(String bucketName, String objectName, String contentType);

    String getPresignedUploadPartUrl(String bucketName, String objectName, String uploadId, int partNumber, int expires);

    List<Integer> listUploadedParts(String bucketName, String objectName, String uploadId);

    void completeMultipartUpload(String bucketName, String objectName, String uploadId);

    void abortMultipartUpload(String bucketName, String objectName, String uploadId);

    ObjectMetadata getObjectMetadata(String bucketName, String objectName);

    /**
     * 重写已存在对象的 Content-Type（服务端同键拷贝，不下载文件内容）。
     * <p>
     * 用于在服务端探测出真实文件类型后，将存储的 Content-Type 锁定为可信值，
     * 避免客户端声明的 Content-Type（如 text/html）在直链访问时被浏览器渲染导致存储型 XSS。
     *
     * @param bucketName  存储桶名称
     * @param objectName  对象名称
     * @param contentType 目标 Content-Type
     */
    void setObjectContentType(String bucketName, String objectName, String contentType);
}
