package com.xy.lucky.oss.client;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OSS 配置属性
 * 支持单实例与多提供者配置：
 * - providers：多对象存储提供者集合
 * - defaultProvider：默认提供者标识
 * - bucketProviderByCode：按桶名后缀 code 路由到指定提供者
 * 同时提供连接参数、超时、path-style 等通用设置
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.oss")
public class OssProperties {

    private String endpoint;
    private String region;
    private Boolean pathStyleAccess = false;
    private String accessKey;
    private String secretKey;
    private Integer maxConnections = 100;
    private Integer maxErrorRetry = 2;
    private Integer requestTimeoutMillis = 60_000;
    private Integer clientExecutionTimeoutMillis = 120_000;
    private Duration connectionTimeout = Duration.ofSeconds(60);
    private Duration socketTimeout = Duration.ofSeconds(60);
    private Integer connectionPoolMaxIdle = 10;
    private Duration connectionPoolKeepAlive = Duration.ofMinutes(5);
    private Integer bucketCacheSeconds = 300;
    private Integer presignedUrlExpiry = 7 * 24 * 60 * 60;
    /**
     * 上传方向（PUT / UploadPart）预签名 URL 有效期（秒），默认 15 分钟。
     * <p>
     * 不能复用 {@link #presignedUrlExpiry}：GET 预签名为下载直链、内嵌在消息体里需要长期有效（7 天），
     * 而 PUT 预签名等价于一张对指定对象键的「写入凭证」，泄漏后可在有效期内任意覆写对象内容，
     * 因此必须短命；断点续传场景由 check 接口按需重新签发，无需长有效期。
     */
    private Integer presignedPutExpiry = 15 * 60;
    /**
     * 单文件 PUT 预签名是否把 Content-MD5（由客户端声明的 identifier 推导）签入 URL。
     * <p>
     * 开启后对象存储会强制校验上传 body 的 md5，从而把 identifier 与真实内容绑定；
     * 但客户端直传时必须携带同值 {@code Content-MD5} 头才能通过签名，故默认关闭，待客户端配合后再开。
     */
    private Boolean signPutContentMd5 = Boolean.FALSE;
    /** 分片上传单文件声明大小上限（默认 5GB），init 阶段拒绝超限声明。 */
    private DataSize maxMultipartSize = DataSize.ofGigabytes(5);
    private String bucketName;
    private Boolean createThumbnail = Boolean.FALSE;
    private Boolean createWatermark = Boolean.FALSE;
    private Boolean compress = Boolean.FALSE;
    private Boolean checkFile = Boolean.FALSE;
    private Boolean calculateDuration = Boolean.TRUE;
    private Map<String, Provider> providers = new LinkedHashMap<>();
    private String defaultProvider;
    private Map<String, String> bucketProviderByCode = new LinkedHashMap<>();

    public boolean isValid() {
        return providers != null && !providers.isEmpty() && defaultProvider != null && !defaultProvider.isEmpty();
    }

    public String getAccessKey() {
        return accessKey == null ? null : accessKey.trim();
    }

    public String getSecretKey() {
        return secretKey == null ? null : secretKey.trim();
    }

    public String getEndpoint() {
        return endpoint == null ? null : endpoint.trim();
    }

    public String getRegion() {
        return region == null ? null : region.trim();
    }

    /**
     * 单个提供者配置
     * 包含 endpoint、region、accessKey、secretKey、pathStyleAccess 等
     * 可选 presignedUrlExpiry（单位：秒）
     */
    @Data
    public static class Provider {
        private String name;
        private String endpoint;
        private String region;
        private String accessKey;
        private String secretKey;
        private Boolean pathStyleAccess = false;
        private Integer presignedUrlExpiry;
        private Integer maxConnections;
        private Duration connectionTimeout;
        private Duration socketTimeout;
        private Integer maxErrorRetry;
        private Integer requestTimeoutMillis;
        private Integer clientExecutionTimeoutMillis;
    }
}
