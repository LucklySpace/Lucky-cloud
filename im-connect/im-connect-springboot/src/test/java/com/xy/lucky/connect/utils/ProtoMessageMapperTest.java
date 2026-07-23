package com.xy.lucky.connect.utils;

import com.xy.lucky.core.model.IMessageWrap;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProtoMessageMapperTest {

    @Test
    void roundTripKeepsEnvelopeFieldsAndData() {
        IMessageWrap<Object> source = IMessageWrap.builder()
                .code(1002)
                .token("secret")
                .requestId("req-1")
                .timestamp(123L)
                .clientIp("127.0.0.1")
                .deviceType("web")
                .deviceName("browser")
                .userAgent("test")
                .message("ok")
                .data(Map.of("type", 701, "toId", "10001"))
                .build();
        source.setMetadata(Map.of("fromId", "10002"));

        IMessageWrap<Object> decoded = ProtoMessageMapper.toPojo(ProtoMessageMapper.toProto(source));

        assertThat(decoded.getCode()).isEqualTo(1002);
        assertThat(decoded.getToken()).isEqualTo("secret");
        assertThat(decoded.getRequestId()).isEqualTo("req-1");
        assertThat(decoded.getTimestamp()).isEqualTo(123L);
        assertThat(decoded.getClientIp()).isEqualTo("127.0.0.1");
        assertThat(decoded.getDeviceType()).isEqualTo("web");
        assertThat(decoded.getMetadata()).containsEntry("fromId", "10002");
        assertThat(decoded.getData()).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsEntry("toId", "10001");
    }
}
