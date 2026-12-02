package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AuthHandlerTest {

    @Test
    void tokenCookieCanAppearAfterOtherCookies() {
        assertThat(AuthHandler.extractTokenFromCookieHeader("theme=dark; token=access-token; locale=zh-CN"))
                .isEqualTo("access-token");
    }

    @Test
    void missingTokenCookieReturnsNull() {
        assertThat(AuthHandler.extractTokenFromCookieHeader("theme=dark; locale=zh-CN")).isNull();
        assertThat(AuthHandler.extractTokenFromCookieHeader(null)).isNull();
    }

    /** TCP 帧鉴权失败：本 handler 是该帧终点，必须释放 ByteBuf（否则每次失败泄漏一个）并关闭连接。 */
    @Test
    void tcpByteBufAuthFailure_releasesBufferAndCloses() {
        AuthHandler handler = new AuthHandler(mock(HeartbeatLoginHandler.class), mock(ClientInboundMessageHandler.class),
                mock(HeartbeatTimeoutWheel.class), new NettyProperties(), true);
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ByteBuf frame = Unpooled.copiedBuffer("{\"token\":\"not-a-jwt\",\"deviceType\":\"web\"}", StandardCharsets.UTF_8);

        ch.writeInbound(frame);

        assertThat(frame.refCnt()).as("鉴权失败帧必须被释放").isZero();
        assertThat(ch.isActive()).isFalse();
        assertThat((Object) ch.readInbound()).as("未鉴权帧不得向后传递").isNull();
    }
}
