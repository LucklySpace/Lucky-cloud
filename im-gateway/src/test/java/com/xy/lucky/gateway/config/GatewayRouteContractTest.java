package com.xy.lucky.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关路由表契约（GW-001/002/004/010/014）。
 * 守护路由转发的关键不变量：StripPrefix、WS Upgrade 谓词、各服务限流阈值、未定义前缀不外泄。
 */
class GatewayRouteContractTest {

    private String read(String resource) throws Exception {
        try (var in = new ClassPathResource(resource).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void webRoutesAuthWithStrictRateLimit() throws Exception {
        String web = read("gateway-routes-web.yml");

        assertThat(web).contains("id: im-auth");
        assertThat(web).contains("uri: lb://im-auth");
        assertThat(web).contains("Path=/auth/**");
        assertThat(web).contains("StripPrefix=1");
        // 无鉴权热点(登录/发码)最严格：稳态 5 r/s 突发 10，按 IP
        assertThat(web).contains("replenishRate: 5");
        assertThat(web).contains("burstCapacity: 10");
        assertThat(web).contains("#{@ipKeyResolver}");
    }

    @Test
    void webRoutesWebsocketRequireUpgradeHeader() throws Exception {
        String web = read("gateway-routes-web.yml");

        assertThat(web).contains("id: im-connect-ws");
        assertThat(web).contains("uri: lb:ws://im-connect");
        assertThat(web).contains("Header=Upgrade,(?i)websocket");
    }

    @Test
    void webRoutesMessageAndOssRateLimits() throws Exception {
        String web = read("gateway-routes-web.yml");

        // im-message 30/60（消息量大阈值偏高）、im-oss 20/40（上传/下载）
        assertThat(web).contains("replenishRate: 30");
        assertThat(web).contains("burstCapacity: 60");
        assertThat(web).contains("replenishRate: 20");
        assertThat(web).contains("burstCapacity: 40");
    }

    @Test
    void wsRoutesOnlyWireConnectAndLive() throws Exception {
        String ws = read("gateway-routes-ws.yml");

        assertThat(ws).contains("id: im-connect");
        assertThat(ws).contains("uri: lb:ws://im-connect");
        assertThat(ws).contains("Path=/im/**");
        assertThat(ws).contains("uri: lb:ws://im-live");
        assertThat(ws).contains("Path=/live/**");
        // ws 网关只做长连接转发，不应出现 HTTP 服务的 lb:// 路由
        assertThat(ws).doesNotContain("lb://im-message");
    }
}
