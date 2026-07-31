package com.xy.lucky.gateway.config;

import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.netty.NettyReactiveWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reactor Netty 入站服务器 socket 调优：面向单机百万长连接。
 *
 * <ul>
 *   <li><b>SO_BACKLOG</b>：accept 队列长度，连接风暴下决定每秒能接多少新连接。Netty 默认取自 OS
 *       {@code somaxconn}，这里显式抬高做兜底（仍受内核 somaxconn 上限约束，见部署手册的 sysctl）。</li>
 *   <li><b>TCP_NODELAY</b>：关闭 Nagle 算法，WS/HTTP 小帧低延迟直发。</li>
 *   <li><b>SO_KEEPALIVE</b>：内核层探活死连接、回收 FD（配合 sysctl 的 tcp_keepalive_* 更快生效，
 *       对海量 WS 长连接尤其重要）。</li>
 *   <li><b>SO_REUSEADDR</b>：快速重启不被 TIME_WAIT 占用端口。</li>
 * </ul>
 *
 * <p>{@code option} 作用于监听用的 ServerSocketChannel，{@code childOption} 作用于每条已接入的连接。
 */
@Configuration
public class NettyServerConfig {

    /** accept 队列长度；最终生效值 = min(soBacklog, OS somaxconn)。 */
    @Value("${lucky.im.gateway.netty.so-backlog:65535}")
    private int soBacklog;

    @Bean
    public WebServerFactoryCustomizer<NettyReactiveWebServerFactory> nettyServerTuning() {
        return factory -> factory.addServerCustomizers(httpServer -> httpServer
                .option(ChannelOption.SO_BACKLOG, soBacklog)
                .option(ChannelOption.SO_REUSEADDR, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.SO_KEEPALIVE, true));
    }
}
