package com.xy.lucky.oss.scan;

/**
 * 单次病毒扫描的引擎级结果。
 * <p>
 * 与业务层的 {@link com.xy.lucky.oss.enums.ScanStatus} 区分：本枚举描述「扫描器这一次给出的判定」，
 * 由 {@link FileScanService} 结合失败策略映射到文件的业务扫描状态。
 */
public enum VirusScanStatus {

    /** 未检出威胁。 */
    CLEAN,

    /** 检出威胁。 */
    INFECTED,

    /** 扫描器不可用、超时或文件超出扫描上限等，未能给出确定判定。 */
    ERROR
}
