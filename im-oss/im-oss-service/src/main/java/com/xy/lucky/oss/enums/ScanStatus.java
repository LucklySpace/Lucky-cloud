package com.xy.lucky.oss.enums;

import java.util.Set;

/**
 * 文件的业务扫描状态机（对齐文档「防毒」状态定义）。
 * <p>
 * 状态存储于 {@code im_oss_file.scan_status}，取值为枚举名。历史数据或未开启扫描时该列为 {@code null}，
 * 语义上等同「无需扫描 / 可服务」。合法流转：
 * <pre>
 *   (null)                         // 未开启扫描：合并即可用
 *   PENDING → SCANNING → PASSED    // 干净，放行消费
 *                      → INFECTED  // 命中病毒，隔离并删除对象
 *                      → FAILED    // 扫描器错误且失败关闭，拦截待恢复重扫
 * </pre>
 * 只有 {@code null} 或 {@link #PASSED} 允许下载 / 秒传复用。
 */
public enum ScanStatus {

    /** 已合并，等待扫描。 */
    PENDING,

    /** 扫描进行中。 */
    SCANNING,

    /** 扫描通过，可对外消费。 */
    PASSED,

    /** 命中病毒，已隔离（删除物理对象），禁止下载/秒传/绑定。 */
    INFECTED,

    /** 扫描失败（错误/超时/超限且失败关闭），拦截，等待恢复重扫。 */
    FAILED;

    private static final Set<ScanStatus> PENDING_STATES = Set.of(PENDING, SCANNING);
    private static final Set<ScanStatus> TERMINAL_STATES = Set.of(PASSED, INFECTED, FAILED);

    /**
     * 是否可对外消费（下载 / 秒传）。{@code null} 视为可服务，兼容历史数据与扫描关闭场景。
     *
     * @param scanStatus 状态名（可空）
     */
    public static boolean isServable(String scanStatus) {
        return scanStatus == null || PASSED.name().equals(scanStatus);
    }

    /**
     * 是否处于待扫描/扫描中的中间态（用于恢复重扫判定）。
     *
     * @param scanStatus 状态名（可空）
     */
    public static boolean isPending(String scanStatus) {
        return scanStatus != null && PENDING_STATES.stream().anyMatch(s -> s.name().equals(scanStatus));
    }

    /**
     * 是否已到达终态（PASSED/INFECTED/FAILED）。恢复重跑时据此避免对已决文件重复扫描/误降级。
     *
     * @param scanStatus 状态名（可空）
     */
    public static boolean isTerminal(String scanStatus) {
        return scanStatus != null && TERMINAL_STATES.stream().anyMatch(s -> s.name().equals(scanStatus));
    }
}
