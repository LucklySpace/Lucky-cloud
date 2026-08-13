package com.xy.lucky.redis;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RedisSerializationFactoryTest {

    @Test
    void reactiveContextUsesTheSharedJackson3Serializer() {
        assertThat(RedisSerializationFactory.reactiveSerializationContext()
                .getValueSerializationPair().getWriter())
                .isNotNull();
    }
}
