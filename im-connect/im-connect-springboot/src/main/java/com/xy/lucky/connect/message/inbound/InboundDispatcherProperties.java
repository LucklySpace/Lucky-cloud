package com.xy.lucky.connect.message.inbound;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * connect 侧客户端上行调度配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "lucky.im.connect.inbound")
public class InboundDispatcherProperties {

    /**
     * 是否启用异步调度。关闭后退化为当前线程直投，便于灰度和故障回退。
     */
    private boolean enabled = true;

    /**
     * 分片数。每个分片一个单线程执行器，保证同一会话键内顺序。
     * 上行处理以投递 MQ 的 IO 为主而非 CPU 密集，分片数跟满核数只会徒增线程。
     */
    private int shards = Math.min(8, Math.max(2, Runtime.getRuntime().availableProcessors()));

    /**
     * 每个分片的排队上限。队列打满即拒绝上行，由客户端重试，避免堆积到 OOM。
     */
    private int queueCapacity = 2048;
}
