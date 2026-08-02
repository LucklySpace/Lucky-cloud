package com.xy.lucky.system.function.config.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.config.domain.SysConfigPo;
import com.xy.lucky.system.function.config.dto.SystemConfigVo;
import com.xy.lucky.system.function.config.mapper.SysConfigMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class SystemConfigCacheService {

    private final SysConfigMapper configMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @EventListener(ApplicationReadyEvent.class)
    public void publishOnReady() {
        publish();
    }

    public void publishAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish();
                }
            });
        } else {
            publish();
        }
    }

    public void publish() {
        List<SysConfigPo> configs = loadEnabledConfigs();
        String version = String.valueOf(System.currentTimeMillis());
        try {
            writeHash(SystemConfigKeys.ALL_HASH, configs);
            writeHash(SystemConfigKeys.CLIENT_HASH, configs.stream()
                    .filter(item -> Integer.valueOf(1).equals(item.getClientVisible()))
                    .toList());
            stringRedisTemplate.opsForValue().set(SystemConfigKeys.VERSION_KEY, version);
            stringRedisTemplate.convertAndSend(SystemConfigKeys.REFRESH_CHANNEL, version);
            log.info("系统参数快照发布完成: event=system.config action=publish status=success all={} client={} version={}",
                    configs.size(),
                    configs.stream().filter(item -> Integer.valueOf(1).equals(item.getClientVisible())).count(),
                    version);
        } catch (Exception e) {
            log.warn("系统参数快照发布失败: event=system.config action=publish status=failed reason={}",
                    e.getMessage(), e);
        }
    }

    public SystemConfigVo.ClientConfig clientConfig() {
        Map<String, CachedConfig> items = readClientFromRedis();
        String version = null;
        if (!items.isEmpty()) {
            version = stringRedisTemplate.opsForValue().get(SystemConfigKeys.VERSION_KEY);
        } else {
            List<SysConfigPo> configs = loadEnabledConfigs().stream()
                    .filter(item -> Integer.valueOf(1).equals(item.getClientVisible()))
                    .toList();
            items = toCachedMap(configs);
            version = String.valueOf(System.currentTimeMillis());
        }
        return toClientConfig(StringUtils.hasText(version) ? version : "0", items);
    }

    public int getInt(String key, int defaultValue) {
        String value = getValue(key);
        if (!StringUtils.hasText(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            log.warn("系统参数不是合法整数: event=system.config action=parse-int status=failed key={} valueLength={}",
                    key, value.length());
            return defaultValue;
        }
    }

    private String getValue(String key) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        try {
            Object payload = stringRedisTemplate.opsForHash().get(SystemConfigKeys.ALL_HASH, key);
            if (payload != null) {
                CachedConfig cached = objectMapper.readValue(String.valueOf(payload), CachedConfig.class);
                return cached.value();
            }
        } catch (Exception e) {
            log.warn("读取系统参数缓存失败，降级查询数据库: event=system.config action=read-cache status=degraded key={} reason={}",
                    key, e.getMessage(), e);
        }
        SysConfigPo po = configMapper.selectOne(new LambdaQueryWrapper<SysConfigPo>()
                .eq(SysConfigPo::getDeleted, 0)
                .eq(SysConfigPo::getStatus, 1)
                .eq(SysConfigPo::getConfigKey, key));
        return po == null ? null : effectiveValue(po);
    }

    private List<SysConfigPo> loadEnabledConfigs() {
        return configMapper.selectList(new LambdaQueryWrapper<SysConfigPo>()
                .eq(SysConfigPo::getDeleted, 0)
                .eq(SysConfigPo::getStatus, 1)
                .orderByAsc(SysConfigPo::getCategory)
                .orderByAsc(SysConfigPo::getConfigKey));
    }

    private Map<String, CachedConfig> readClientFromRedis() {
        try {
            Map<Object, Object> raw = stringRedisTemplate.opsForHash().entries(SystemConfigKeys.CLIENT_HASH);
            Map<String, CachedConfig> result = new LinkedHashMap<>();
            raw.forEach((key, value) -> {
                if (key != null && value != null) {
                    try {
                        result.put(String.valueOf(key), objectMapper.readValue(String.valueOf(value), CachedConfig.class));
                    } catch (Exception e) {
                        log.warn("解析客户端系统参数缓存失败: event=system.config action=parse-client-cache status=failed key={} reason={}",
                                key, e.getMessage(), e);
                    }
                }
            });
            return result;
        } catch (Exception e) {
            log.warn("读取客户端系统参数缓存失败，降级查询数据库: event=system.config action=read-client-cache status=degraded reason={}",
                    e.getMessage(), e);
            return Map.of();
        }
    }

    private void writeHash(String key, List<SysConfigPo> configs) throws JsonProcessingException {
        Map<String, CachedConfig> cached = toCachedMap(configs);
        if (cached.isEmpty()) {
            stringRedisTemplate.delete(key);
            return;
        }
        Map<String, String> payload = new LinkedHashMap<>();
        for (Map.Entry<String, CachedConfig> entry : cached.entrySet()) {
            payload.put(entry.getKey(), objectMapper.writeValueAsString(entry.getValue()));
        }
        String tmpKey = key + ":tmp:" + UUID.randomUUID();
        stringRedisTemplate.opsForHash().putAll(tmpKey, payload);
        stringRedisTemplate.rename(tmpKey, key);
    }

    private Map<String, CachedConfig> toCachedMap(List<SysConfigPo> configs) {
        Map<String, CachedConfig> result = new LinkedHashMap<>();
        for (SysConfigPo config : configs) {
            result.put(config.getConfigKey(), CachedConfig.from(config, effectiveValue(config)));
        }
        return result;
    }

    private SystemConfigVo.ClientConfig toClientConfig(String version, Map<String, CachedConfig> items) {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, Map<String, Object>> groups = new LinkedHashMap<>();
        for (CachedConfig item : items.values()) {
            Object value = typedValue(item.valueType(), item.value());
            values.put(item.key(), value);
            groups.computeIfAbsent(item.category(), ignored -> new LinkedHashMap<>()).put(item.key(), value);
        }
        return new SystemConfigVo.ClientConfig(version, values, groups);
    }

    private Object typedValue(String valueType, String value) {
        if (value == null) {
            return null;
        }
        try {
            return switch (normalize(valueType)) {
                case "boolean" -> Boolean.parseBoolean(value);
                case "number" -> new BigDecimal(value.trim());
                case "json" -> objectMapper.readValue(value, Object.class);
                default -> value;
            };
        } catch (Exception e) {
            log.warn("系统参数值类型转换失败: event=system.config action=convert-value status=failed type={} valueLength={} reason={}",
                    valueType, value.length(), e.getMessage(), e);
            return value;
        }
    }

    private String effectiveValue(SysConfigPo config) {
        return StringUtils.hasText(config.getConfigValue()) ? config.getConfigValue() : config.getDefaultValue();
    }

    private String normalize(String valueType) {
        return StringUtils.hasText(valueType) ? valueType.trim().toLowerCase(Locale.ROOT) : "string";
    }

    public record CachedConfig(
            String key,
            String name,
            String category,
            String scope,
            String valueType,
            String value,
            String defaultValue,
            String options,
            String description,
            OffsetDateTime updatedAt
    ) {
        static CachedConfig from(SysConfigPo po, String effectiveValue) {
            return new CachedConfig(
                    po.getConfigKey(),
                    po.getConfigName(),
                    po.getCategory(),
                    po.getScope(),
                    po.getValueType(),
                    effectiveValue,
                    po.getDefaultValue(),
                    po.getOptions(),
                    po.getDescription(),
                    po.getUpdatedAt()
            );
        }
    }
}
