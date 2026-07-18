package com.xy.lucky.message.sensitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SensitiveWordFilterConfigTest {

    @Test
    void blockFilterHasDedicatedInjectionType() {
        SensitiveWordFilterConfig config = new SensitiveWordFilterConfig();
        SensitiveWordProperties properties = new SensitiveWordProperties();
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ObjectMapper objectMapper = new ObjectMapper();

        SensitiveWordFilter mask = config.sensitiveWordFilter(properties, redis, objectMapper);
        BlockSensitiveWordFilter block = config.blockSensitiveWordFilter(properties, redis, objectMapper);

        assertThat(block).isNotSameAs(mask);
        assertThat(mask).isNotInstanceOf(BlockSensitiveWordFilter.class);
    }
}
