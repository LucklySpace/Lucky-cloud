package com.xy.lucky.connect.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.List;

/**
 * Netty 配置属性类
 * <p>
 * 对应 application.yml 中的 netty.config 配置
 * <pre>
 * netty:
 *   config:
 *     protocol: proto
 *     heartBeatTime: 30000
 *     bossThreadSize: 4
 *     workThreadSize: 16
 *     tcp:
 *       enable: false
 *       port:
 *         - 9000
 *     websocket:
 *       path: /im
 *       enable: true
 *       port:
 *         - 19000
 * </pre>
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.connect.netty")
public class NettyProperties {

    /**
     * 序列化协议：json 或 proto
     */
    private String protocol = "proto";

    /**
     * 心跳间隔时间（毫秒）
     */
    private int heartBeatTime = 30000;

    /**
     * 超时时间（毫秒）
     */
    private int timeout = 5000;

    /**
     * Boss 线程池大小
     */
    private int bossThreadSize = 4;

    /**
     * Worker 线程池大小
     */
    private int workThreadSize = 16;

    /**
     * 是否启用多设备登录
     */
    private Boolean multiDeviceEnabled = false;

    /**
     * 出站写缓冲低水位（字节）。低于此值 channel 恢复可写(isWritable=true)。
     */
    private int writeBufferLowWaterMark = 32 * 1024;

    /**
     * 出站写缓冲高水位（字节）。超过此值 channel 变不可写(isWritable=false)，
     * 推送路径据此背压，避免慢消费者导致出站缓冲无上限堆积 OOM。
     */
    private int writeBufferHighWaterMark = 64 * 1024;

    /**
     * 握手/鉴权阶段读空闲超时（秒）。连接建立后若在此时间内未完成鉴权则关闭，
     * 防止半开连接（slowloris 式）耗尽资源；鉴权成功后该超时被移除，改由心跳治理。
     */
    private int handshakeTimeoutSeconds = 10;

    /**
     * 单节点最大连接数护栏。0 表示不限制（默认）。
     * 设为节点承载力(fd/内存)的安全阈值(如 80%)后，超限的新连接会在 TCP 建立即被拒绝关闭，
     * 保护节点不因过载 OOM/fd 耗尽而整体不可用（雪崩自保）。
     */
    private int maxConnections = 0;

    /**
     * 服务端 accept 队列长度。最大在线/突发建连时，过小会导致握手排队和连接失败。
     */
    private int soBacklog = 8192;

    /**
     * 每连接接收缓冲区大小。IM 长连接多数为空闲/小包，默认保持 16KB，避免空闲连接直接内存膨胀。
     */
    private int receiveBufferBytes = 16 * 1024;

    /**
     * WebSocket HTTP 握手阶段聚合上限。
     */
    private int httpAggregatorMaxContentLength = 128 * 1024;

    /**
     * TCP 配置
     */
    @NestedConfigurationProperty
    private TcpConfig tcp = new TcpConfig();

    /**
     * WebSocket 配置
     */
    @NestedConfigurationProperty
    private WebSocketConfig websocket = new WebSocketConfig();

    /**
     * TCP 配置
     */
    @Data
    public static class TcpConfig {
        /**
         * 是否启用 TCP
         */
        private boolean enable = false;

        /**
         * TCP 监听端口列表
         */
        private List<Integer> port;

        /**
         * TCP 帧最大长度。
         */
        private int maxFrameLength = 10 * 1024 * 1024;
    }

    /**
     * WebSocket 配置
     */
    @Data
    public static class WebSocketConfig {
        /**
         * WebSocket 路径
         */
        private String path = "/im";

        /**
         * 是否启用 WebSocket
         */
        private boolean enable = true;

        /**
         * WebSocket 监听端口列表
         */
        private List<Integer> port;

        /**
         * WebSocket 单帧最大载荷。
         */
        private int maxFramePayloadLength = 640 * 1024;
    }
}
