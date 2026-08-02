package com.xy.lucky.translation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.translation.config.TranslationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TranslationCacheService {

    private static final String PREFIX = "im:translation:v1:";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final TranslationProperties properties;

    public Optional<TranslationResult> get(String key) {
        try {
            String value = stringRedisTemplate.opsForValue().get(PREFIX + key);
            if (!StringUtils.hasText(value)) {
                return Optional.empty();
            }
            TranslationResult result = objectMapper.readValue(value, TranslationResult.class);
            result.setCached(true);
            return Optional.of(result);
        } catch (Exception ex) {
            log.warn("翻译缓存读取失败: event=translation.cache action=get status=failed key={} reason={}",
                    key, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public void put(String key, TranslationResult result) {
        try {
            Duration ttl = properties.getCacheTtl();
            stringRedisTemplate.opsForValue().set(PREFIX + key, objectMapper.writeValueAsString(result), ttl);
        } catch (Exception ex) {
            log.warn("翻译缓存写入失败: event=translation.cache action=put status=failed key={} reason={}",
                    key, ex.getMessage(), ex);
        }
    }

    public void evict(String key) {
        try {
            stringRedisTemplate.delete(PREFIX + key);
        } catch (Exception ex) {
            log.warn("翻译缓存删除失败: event=translation.cache action=evict status=failed key={} reason={}",
                    key, ex.getMessage(), ex);
        }
    }
}
