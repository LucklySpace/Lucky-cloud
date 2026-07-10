package com.xy.lucky.utils.json;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonLongIdTest {

    private record LongIdPayload(Long id, long primitiveId, BigInteger traceId) {
    }

    @Test
    void jacksonUtilsSerializesLongIdsAsString() {
        String json = JacksonUtils.toJSONString(new LongIdPayload(
                675372131139190800L,
                675372131139190784L,
                new BigInteger("675372131139190801")
        ));

        assertThat(json).contains("\"id\":\"675372131139190800\"");
        assertThat(json).contains("\"primitiveId\":\"675372131139190784\"");
        assertThat(json).contains("\"traceId\":\"675372131139190801\"");
    }

    @Test
    void longIdModuleSerializesLongIdsAsString() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        LuckyJacksonLongIdModule.register(mapper);

        String json = mapper.writeValueAsString(new LongIdPayload(
                675372131139190800L,
                675372131139190784L,
                new BigInteger("675372131139190801")
        ));

        assertThat(json).contains("\"id\":\"675372131139190800\"");
        assertThat(json).contains("\"primitiveId\":\"675372131139190784\"");
        assertThat(json).contains("\"traceId\":\"675372131139190801\"");
    }
}
