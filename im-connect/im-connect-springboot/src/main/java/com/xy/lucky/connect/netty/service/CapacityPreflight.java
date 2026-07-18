package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.factory.NettyEventLoopFactory;

import java.lang.management.ManagementFactory;

/** 单机大容量启动前置检查：配置无法满足连接目标时直接拒绝启动监听端口。 */
public final class CapacityPreflight {

    private CapacityPreflight() {
    }

    public static void validate(NettyProperties properties) {
        if (!properties.isCapacityPreflightEnabled() || properties.getMaxConnections() <= 0) {
            return;
        }
        long maxFileDescriptors = resolveMaxFileDescriptors();
        boolean linux = System.getProperty("os.name", "").toLowerCase().contains("linux");
        validate(properties, maxFileDescriptors, Runtime.getRuntime().maxMemory(),
                NettyEventLoopFactory.isEpollEnabled(), linux);
    }

    static void validate(NettyProperties properties, long maxFileDescriptors, long maxHeapBytes,
                         boolean epollEnabled, boolean linux) {
        long connections = properties.getMaxConnections();
        long requiredFileDescriptors = connections + properties.getCapacityReservedFileDescriptors();
        if (maxFileDescriptors <= 0 || maxFileDescriptors < requiredFileDescriptors) {
            throw new IllegalStateException("单机连接容量预检失败: maxFd=" + maxFileDescriptors
                    + ", requiredFd=" + requiredFileDescriptors
                    + " (maxConnections=" + connections + ")");
        }

        long requiredHeap;
        try {
            requiredHeap = Math.addExact(properties.getCapacityReservedHeapBytes(),
                    Math.multiplyExact(connections, properties.getEstimatedHeapBytesPerConnection()));
        } catch (ArithmeticException overflow) {
            throw new IllegalStateException("单机连接容量预检失败: 堆内存预算溢出", overflow);
        }
        if (maxHeapBytes < requiredHeap) {
            throw new IllegalStateException("单机连接容量预检失败: maxHeapBytes=" + maxHeapBytes
                    + ", requiredHeapBytes=" + requiredHeap
                    + " (estimatedPerConnection=" + properties.getEstimatedHeapBytesPerConnection() + ")");
        }

        if (connections >= 500_000 && (!linux || !epollEnabled)) {
            throw new IllegalStateException("单机 50 万以上连接必须运行在 Linux native epoll 上"
                    + " (linux=" + linux + ", epoll=" + epollEnabled + ")");
        }
    }

    private static long resolveMaxFileDescriptors() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.UnixOperatingSystemMXBean unixBean) {
            return unixBean.getMaxFileDescriptorCount();
        }
        return -1L;
    }
}
