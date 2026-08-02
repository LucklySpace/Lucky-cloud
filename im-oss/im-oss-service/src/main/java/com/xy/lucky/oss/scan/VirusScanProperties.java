package com.xy.lucky.oss.scan;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 病毒扫描配置。默认关闭：未显式开启时，文件合并即视为可用，保持既有行为不变。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.oss.virus-scan")
public class VirusScanProperties {

    /** 是否启用异步病毒扫描。 */
    private boolean enabled = false;

    /** 扫描器类型：clamav 为原生 clamd TCP，http 为带鉴权的扫描代理。 */
    private String type = "clamav";

    /** clamd 主机。 */
    private String host = "localhost";

    /** clamd 端口。 */
    private int port = 3310;

    /** 连接超时。 */
    private Duration connectTimeout = Duration.ofSeconds(5);

    /** 读超时（覆盖单文件扫描耗时，压缩包/大文件宜适当放大）。 */
    private Duration readTimeout = Duration.ofSeconds(60);

    /** INSTREAM 分块字节数。 */
    private int chunkSize = 64 * 1024;

    /** 扫描大小上限（字节，0 表示不在应用层限制、交由 clamd 的 StreamMaxLength 约束）。 */
    private long maxScanSizeBytes = 0L;

    /**
     * 扫描器错误/超时/超限时的策略：
     * <ul>
     *   <li>{@code true}（失败关闭，默认）：判为 FAILED，文件不可下载、不可秒传，等待恢复重扫；</li>
     *   <li>{@code false}（失败放行）：判为 PASSED，仅记录告警。</li>
     * </ul>
     * 命中病毒（INFECTED）与该开关无关，恒定拦截。
     */
    private boolean failClosed = true;

    /** 卡在 PENDING/SCANNING 超过该时长的扫描任务，由定时恢复重新提交（秒）。 */
    private long recoveryStuckSeconds = 5 * 60;

    /** 扫描器错误时的最大重试次数（失败关闭下，超过则判 FAILED）。 */
    private int maxRetries = 2;

    /** HTTP 扫描代理地址，例如 http://host:3311/api/v1/scan。 */
    private String endpoint;

    /** HTTP 扫描代理密钥，请求时写入 X-Api-Key。 */
    private String apiKey;
}
