package com.xy.lucky.risk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "lucky.im.risk")
public record RiskProperties(
        Boolean enabled,
        Duration snapshotRefreshInterval,
        int auditQueueCapacity,
        int auditBatchSize,
        Duration auditFlushInterval,
        int allowAuditSampleBasisPoints,
        Boolean failClosedForLogin
) {
    public RiskProperties {
        enabled = enabled == null || enabled;
        failClosedForLogin = failClosedForLogin == null || failClosedForLogin;
        snapshotRefreshInterval = snapshotRefreshInterval == null ? Duration.ofSeconds(3) : snapshotRefreshInterval;
        auditQueueCapacity = auditQueueCapacity <= 0 ? 65_536 : auditQueueCapacity;
        auditBatchSize = auditBatchSize <= 0 ? 256 : auditBatchSize;
        auditFlushInterval = auditFlushInterval == null ? Duration.ofMillis(200) : auditFlushInterval;
        if (allowAuditSampleBasisPoints < 0 || allowAuditSampleBasisPoints > 10_000) {
            throw new IllegalArgumentException("allow-audit-sample-basis-points 必须在 0 到 10000 之间");
        }
    }
}
