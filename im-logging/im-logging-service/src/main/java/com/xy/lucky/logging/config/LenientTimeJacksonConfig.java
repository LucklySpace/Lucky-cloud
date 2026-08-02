package com.xy.lucky.logging.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 采集端上报的 timestamp 可能是 epoch 毫秒(数字),而 {@code LogRecordVo.timestamp} 为 LocalDateTime——
 * jsr310 默认<b>拒收裸数字</b>,导致整批 {@code /api/logs/batch} 反序列化失败(400)、日志全丢。
 *
 * <p>此处放宽 LocalDateTime 的入站解析:数字按 epoch 毫秒解、字符串按 ISO 解、空则留 null(由服务端补 now())。
 * 既兼容存量客户端(仍发数字),又保证单条坏时间戳不再打挂整批。仅影响入站解码,不改查询返回的序列化。
 */
@Configuration
public class LenientTimeJacksonConfig {

    @Bean
    Jackson2ObjectMapperBuilderCustomizer lenientLocalDateTimeDeserializer() {
        return builder -> builder.deserializerByType(LocalDateTime.class, new JsonDeserializer<>() {
            @Override
            public LocalDateTime deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                if (p.currentToken() != null && p.currentToken().isNumeric()) {
                    return LocalDateTime.ofInstant(Instant.ofEpochMilli(p.getLongValue()), ZoneId.systemDefault());
                }
                String s = p.getValueAsString();
                return (s == null || s.isBlank()) ? null : LocalDateTime.parse(s);
            }
        });
    }
}
