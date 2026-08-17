package com.xy.lucky.auth.service.impl;

import com.xy.lucky.core.constants.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 客户端可见配置提供者：读 im-system 发布的 {@code im:config:client} 快照
 * （im_config 中 {@code scope∈{CLIENT,BOTH}} 的行，服务端密钥类 {@code scope=SERVER} 天然不在其中）。
 *
 * <p>随登录响应 {@code LoginVo.clientConfig} 下发，客户端据此配置 UI/功能位——对齐主流 IM
 * 「配置随会话建立下发」的做法，免额外拉取往返。读快照失败时返回空 Map（fail-open，不阻断登录）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClientConfigProvider {

    /** 与 im-system {@code ImConfigCacheService.CLIENT_CONFIG_HASH} 同键（跨服务裸串契约）。 */
    private static final String CLIENT_CONFIG_HASH = RedisKeys.Config.CLIENT;

    private final StringRedisTemplate stringRedisTemplate;

    /** 客户端可见配置快照（config_key → config_value 裸串；客户端按 value_type 自解析）。 */
    public Map<String, String> snapshot() {
        try {
            Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(CLIENT_CONFIG_HASH);
            if (entries.isEmpty()) {
                return Map.of();
            }
            Map<String, String> result = new HashMap<>(entries.size());
            entries.forEach((k, v) -> result.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
            return result;
        } catch (Exception e) {
            log.warn("读取客户端配置快照失败(降级空): event=auth.client-config action=snapshot status=degraded reason={}",
                    e.getMessage());
            return Map.of();
        }
    }
}
