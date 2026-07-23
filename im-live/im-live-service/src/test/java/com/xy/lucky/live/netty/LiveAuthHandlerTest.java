package com.xy.lucky.live.netty;

import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.live.constant.Constants;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 信令握手鉴权：走真实 pipeline（HttpServerCodec → 鉴权 → WebSocketServerProtocolHandler），
 * 用原始 HTTP 报文喂入，断言 401 / 101 与身份绑定。
 *
 * <p>成功用例同时是 URI 重写的回归测试：{@code WebSocketServerProtocolHandler} 默认严格比较路径，
 * 若鉴权后不把 {@code /live?token=...} 重写回 {@code /live}，握手不会返回 101。</p>
 */
class LiveAuthHandlerTest {

    private static final PrometheusMeterRegistry METRICS = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);

    private static EmbeddedChannel channel() {
        return new EmbeddedChannel(
                new HttpServerCodec(),
                new HttpObjectAggregator(65535),
                new LiveAuthHandler(METRICS),
                new WebSocketServerProtocolHandler(Constants.WS_PATH));
    }

    private static ByteBuf upgradeRequest(String uri) {
        String raw = "GET " + uri + " HTTP/1.1\r\n"
                + "Host: localhost\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n"
                + "Sec-WebSocket-Version: 13\r\n\r\n";
        return Unpooled.copiedBuffer(raw, StandardCharsets.US_ASCII);
    }

    private static String readResponse(EmbeddedChannel ch) {
        ByteBuf out = ch.readOutbound();
        assertThat(out).as("握手应有响应").isNotNull();
        try {
            return out.toString(StandardCharsets.US_ASCII);
        } finally {
            out.release();
        }
    }

    @Test
    void 无令牌_返回401并关闭连接() {
        EmbeddedChannel ch = channel();

        ch.writeInbound(upgradeRequest(Constants.WS_PATH));

        assertThat(readResponse(ch)).startsWith("HTTP/1.1 401");
        assertThat(ch.isActive()).isFalse();
    }

    @Test
    void 伪造令牌_返回401() {
        EmbeddedChannel ch = channel();

        ch.writeInbound(upgradeRequest(Constants.WS_PATH + "?token=not-a-jwt"));

        assertThat(readResponse(ch)).startsWith("HTTP/1.1 401");
        assertThat(ch.isActive()).isFalse();
    }

    @Test
    void 有效令牌_握手成功并绑定可信userId() {
        EmbeddedChannel ch = channel();
        String token = JwtUtil.createToken("10001", 1L, 1, ChronoUnit.HOURS);

        ch.writeInbound(upgradeRequest(Constants.WS_PATH + "?token=" + token));

        assertThat(readResponse(ch)).startsWith("HTTP/1.1 101");
        assertThat(ch.attr(LiveAuthHandler.USER_ID_ATTR).get()).isEqualTo("10001");
        assertThat(ch.isActive()).isTrue();
    }

    @Test
    void 网关口径的accessToken参数同样被接受() {
        EmbeddedChannel ch = channel();
        String token = JwtUtil.createToken("10002", 1L, 1, ChronoUnit.HOURS);

        ch.writeInbound(upgradeRequest(Constants.WS_PATH + "?accessToken=" + token));

        assertThat(readResponse(ch)).startsWith("HTTP/1.1 101");
        assertThat(ch.attr(LiveAuthHandler.USER_ID_ATTR).get()).isEqualTo("10002");
    }
}
