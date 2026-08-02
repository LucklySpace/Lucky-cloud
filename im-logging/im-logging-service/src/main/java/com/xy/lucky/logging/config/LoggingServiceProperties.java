package com.xy.lucky.logging.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.stereotype.Component;

/**
 * im-logging 服务端配置(前缀 {@code lucky.im.logging})。
 *
 * <p>多数据源:{@link #store} 选择存储后端(postgres 默认 / clickhouse);高吞吐:{@link Pipeline} 进程内
 * 批量管道把「采集入口」与「落库」解耦——采集侧只入队(非阻塞),落库侧攒批批量写,打满即丢弃,
 * 不引入 MQ、不反噬业务、不 OOM。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.logging")
public class LoggingServiceProperties {

    /** 存储后端:{@code postgres}(默认) | {@code clickhouse}。 */
    private String store = "postgres";

    @NestedConfigurationProperty
    private Pipeline pipeline = new Pipeline();

    @NestedConfigurationProperty
    private ClickHouse clickhouse = new ClickHouse();

    @Data
    public static class ClickHouse {
        /** JDBC 地址,如 jdbc:ch://127.0.0.1:8123/logs。仅 store=clickhouse 时使用。 */
        private String url = "jdbc:ch://127.0.0.1:8123/default";
        private String username = "default";
        private String password = "";
        /** 连接池上限(列式批量写并发不需大)。 */
        private int poolSize = 4;
        /** 目标表名。 */
        private String table = "im_logs";
    }

    @Data
    public static class Pipeline {
        /** 是否启用进程内批量管道(关=直写,便于排查)。 */
        private boolean enabled = true;
        /** 有界缓冲容量;打满即丢弃(采集侧永不阻塞、永不 OOM)。 */
        private int ringBufferSize = 65536;
        /** 落库工作线程数。 */
        private int threadCount = 2;
        /** 单批最大条数(攒够即刷,利于列式/批量写)。 */
        private int batchSize = 500;
        /** 攒批最长等待(毫秒):到点即使不满也刷,保证落库时效。 */
        private long flushIntervalMs = 1000;
    }
}
