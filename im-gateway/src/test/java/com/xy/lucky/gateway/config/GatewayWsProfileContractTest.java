package com.xy.lucky.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WS 网关配置硬约束契约（GW-090/091/092）。
 * 守护三个「配错即生产事故」的回归项：
 * <ul>
 *   <li>httpclient.pool.type 必须为 elastic（严禁 fixed，否则并发 WS 被卡死在池容量→击穿百万连接）</li>
 *   <li>netty 只设 connection-timeout，刻意不设 idle-timeout（WS 长连接大部分时间空闲，设了误杀活跃连接）</li>
 *   <li>websocket.max-frame-payload-length=65536（64KB 帧上限，防超大帧打爆内存）</li>
 * </ul>
 */
class GatewayWsProfileContractTest {

    @Test
    void wsProfileUsesElasticHttpClientPool() throws Exception {
        String ws = read("application-ws.yml");

        assertThat(ws).contains("type: elastic");
        assertThat(ws).doesNotContain("type: fixed");
    }

    @Test
    void wsProfileDoesNotSetIdleTimeout() throws Exception {
        String ws = read("application-ws.yml");

        // 只允许出现在注释里（全角冒号），不允许作为配置键（半角冒号）
        assertThat(ws).doesNotContain("idle-timeout:");
        assertThat(ws).contains("connection-timeout: 30s");
    }

    @Test
    void wsProfileCapsWebsocketFrameSize() throws Exception {
        String ws = read("application-ws.yml");

        assertThat(ws).contains("max-frame-payload-length: 65536");
    }

    @Test
    void webProfileDoesNotUseElasticWsPool() throws Exception {
        String web = read("application-web.yml");

        // web 网关不走 WS 升级池，不应出现弹性 WS 池配置
        assertThat(web).doesNotContain("max-frame-payload-length");
    }

    private String read(String resource) throws Exception {
        try (var in = new ClassPathResource(resource).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
