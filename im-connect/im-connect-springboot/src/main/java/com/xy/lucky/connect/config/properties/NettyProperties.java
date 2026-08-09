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

    /** EventLoop 每轮可用于 IO 的比例，剩余时间处理普通任务。 */
    private int eventLoopIoRatio = 80;

    /** 同时执行的登录任务上限；虚拟线程也必须有 admission control，避免登录风暴压垮 Redis。 */
    private int maxConcurrentLogins = 2048;

    /** Redis 路由清理固定工作线程数。 */
    private int routeCleanupThreads = Math.min(16, Math.max(4, Runtime.getRuntime().availableProcessors()));

    /** Redis 路由清理等待队列；满时依赖短 TTL 最终清理，绝不反压 Netty EventLoop。 */
    private int routeCleanupQueueCapacity = 32768;

    /** Redis 用户路由 TTL（秒）。必须覆盖心跳批处理延迟及短暂 Redis 故障窗口。 */
    private int routeTtlSeconds = 120;

    /** 心跳路由续期的非阻塞等待队列容量。 */
    private int heartbeatRefreshQueueCapacity = 262_144;

    /** 单次 Redis pipeline 的 EXPIRE 命令数。 */
    private int heartbeatRefreshBatchSize = 5_000;

    /** 低流量下 pipeline 的最长等待时间（毫秒）。 */
    private int heartbeatRefreshFlushIntervalMs = 50;

    /** Netty 自适应读缓冲的初始值。 */
    private int receiveAllocatorInitialBytes = 1024;

    /**
     * Netty 自适应读缓冲上限。
     *
     * <p>自适应分配器会按实际读到的字节数上下调整每连接的读缓冲，并在**上限附近保持一段时间**。
     * IM 报文以百字节量级为主，64KB 上限意味着偶发大包会把该连接的读缓冲长期抬到 64KB；
     * 百万连接尺度下这是数十 GB 的差别，十亿尺度下不可接受。16KB 仍留有 IM 报文数十倍的余量。</p>
     */
    private int receiveAllocatorMaxBytes = 16 * 1024;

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
     * 每来源 IP 连接护栏（{@link com.xy.lucky.connect.netty.PerIpConnectionLimitHandler}）总开关。
     * 关闭（默认）时该 handler 根本不加入 pipeline，零每连接开销；开启后用下面两项阈值治理。
     * 与 {@link #getMaxConnections()} 同风格由部署侧显式启用。
     */
    private boolean perIpLimitEnabled = false;

    /**
     * 单个来源 IP 的最大并发连接数（仅当 {@link #isPerIpLimitEnabled()} 开启时生效；0 表示该子项不限制）。
     * <p>
     * 直连场景(未经反代)下防单 IP 连接洪水耗尽 fd/内存；<b>一旦前置 Nginx/CDN，Netty 只看到回源 IP</b>，
     * 每 IP 应以边缘 {@code limit_conn} 为权威，本项对回源/环回地址自动跳过（见 PerIpConnectionLimitHandler）。
     */
    private int maxConnectionsPerIp = 30;

    /**
     * 单个来源 IP 每秒最大新建连接数(固定 1 秒窗口，仅当护栏开启时生效；0 表示该子项不限制)。
     * 防 connect/disconnect 抖动式洪水。与 {@link #getMaxConnectionsPerIp()} 同样在代理场景下让位给边缘 {@code limit_req}。
     */
    private int maxNewConnectionsPerIpPerSecond = 20;

    /**
     * 每 IP 限流跟踪表的最大条目数（内存护栏）。distinct 源 IP 超过此值视为伪源洪水，
     * 新 IP 的连接直接拒绝，避免跟踪表本身被打爆成内存 DoS。
     */
    private int maxTrackedIps = 200_000;

    /** 启动时强校验单机 fd、堆内存和 epoll；生产百万连接必须开启。 */
    private boolean capacityPreflightEnabled = false;

    /** 除客户端连接外，为监听端口、Redis/MQ、日志及诊断保留的 fd。 */
    private long capacityReservedFileDescriptors = 65_536L;

    /** 容量预检采用的保守堆内存预算（每条在线连接）。 */
    private long estimatedHeapBytesPerConnection = 4_096L;

    /** 非连接对象、框架、突发消息和 GC 安全余量。 */
    private long capacityReservedHeapBytes = 2L * 1024 * 1024 * 1024;

    /**
     * 服务端 accept 队列长度。最大在线/突发建连时，过小会导致握手排队和连接失败。
     */
    private int soBacklog = 8192;

    /**
     * 每连接内核接收缓冲区大小（SO_RCVBUF）。<b>0 = 不设置，交给内核自动调优（默认，推荐）</b>。
     *
     * <p>显式设置 SO_RCVBUF 会<b>关闭该 socket 的内核自动调优</b>（{@code tcp_moderate_rcvbuf}），
     * 缓冲区被钉死在给定值上，不再随实际流量伸缩。IM 连接绝大多数时间空闲且只收小包，
     * 固定 16KB 在百万连接下就是 16GB 内核内存的上界，十亿级更无从谈起。
     *
     * <p>置 0 后内核从 {@code net.ipv4.tcp_rmem} 的最小值起步（通常 4KB），按需增长、空闲回落——
     * 对"海量空闲连接 + 偶发小包"这一 IM 典型负载，自动调优严格优于任何固定值。
     * 仅在确有大吞吐单连接场景（如文件直传）时才考虑设固定值。
     */
    private int receiveBufferBytes = 0;

    /**
     * WebSocket HTTP 握手阶段聚合上限。握手请求实际只有 1KB 量级（请求行 + 头部 + Cookie），
     * 128KB 既无必要，又给了「大量连接各发一个超大握手体」的内存耗尽攻击可乘之机。
     * 该 handler 在握手完成后即被剪除，不影响正常报文尺寸。
     */
    private int httpAggregatorMaxContentLength = 16 * 1024;

    /**
     * 单连接上行业务消息的速率上限（令牌桶补充速率，条/秒）。0 或负数表示不限制（默认）。
     * <p>
     * 现有背压只到分片队列粒度：单个已鉴权连接可高频 flood 上行，填满其会话亲和分片的有界队列，
     * 令同分片其他用户被快速拒绝（SEND_FAILED）。此项为每连接消息级令牌桶，超频帧被丢弃并回执
     * SEND_FAILED（不断连，偶发突发不应断连）。桶状态挂在 channel 的 AttributeKey 上、仅在该连接
     * 所属 EventLoop 线程内访问，故无锁、O(1)、不阻塞 EventLoop。
     * 与 {@link #getMaxConnections()} 同约定：代码默认 0（关闭），由部署侧按需开启为宽松阈值。
     */
    private int maxUpstreamMessagesPerSecond = 0;

    /**
     * 上行令牌桶的突发容量（桶上限，允许的瞬时突发条数）。0 或负数时回退为 {@link #getMaxUpstreamMessagesPerSecond()}
     * （即 1 秒突发额度）。用于吸收客户端重连后补发 ACK / 批量操作等合法突发，避免误伤。
     */
    private int upstreamMessageBurst = 0;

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
