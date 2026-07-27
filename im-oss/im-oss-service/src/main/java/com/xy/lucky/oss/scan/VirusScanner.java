package com.xy.lucky.oss.scan;

import java.io.InputStream;

/**
 * 病毒扫描 SPI。
 * <p>
 * 与 {@link com.xy.lucky.oss.review.ImageContentReviewService} 同为可插拔的内容安全能力：
 * 默认接入 ClamAV（{@link ClamavVirusScanner}），也可替换为云厂商扫描、沙箱检测等实现。
 * 实现应当是无副作用的纯检测——是否删除对象、如何推进业务状态由 {@link FileScanService} 决定。
 */
public interface VirusScanner {

    /**
     * 扫描一段数据流。实现不负责关闭 {@code data}，由调用方管理其生命周期。
     *
     * @param data 待扫描内容流
     * @param size 内容字节数（用于扫描上限判断，未知时传负数）
     * @return 扫描结果；扫描器自身异常应收敛为 {@link VirusScanStatus#ERROR} 而非抛出
     */
    VirusScanResult scan(InputStream data, long size);
}
