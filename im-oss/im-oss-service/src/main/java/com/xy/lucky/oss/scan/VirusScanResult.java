package com.xy.lucky.oss.scan;

/**
 * 病毒扫描结果。
 *
 * @param status    引擎判定
 * @param engine    扫描引擎标识（如 {@code clamav}）
 * @param signature 命中的威胁特征名（仅 {@link VirusScanStatus#INFECTED} 时有值）
 * @param detail    附加说明（错误原因、引擎原始响应等）
 */
public record VirusScanResult(VirusScanStatus status, String engine, String signature, String detail) {

    public static VirusScanResult clean(String engine) {
        return new VirusScanResult(VirusScanStatus.CLEAN, engine, null, null);
    }

    public static VirusScanResult infected(String engine, String signature) {
        return new VirusScanResult(VirusScanStatus.INFECTED, engine, signature, null);
    }

    public static VirusScanResult error(String engine, String detail) {
        return new VirusScanResult(VirusScanStatus.ERROR, engine, null, detail);
    }

    public boolean clean() {
        return status == VirusScanStatus.CLEAN;
    }

    public boolean infected() {
        return status == VirusScanStatus.INFECTED;
    }

    public boolean error() {
        return status == VirusScanStatus.ERROR;
    }
}
