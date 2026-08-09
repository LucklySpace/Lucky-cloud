package com.xy.lucky.system.function.imconfig.service;

import com.xy.lucky.system.function.imconfig.domain.ImConfigPo;
import com.xy.lucky.system.function.imconfig.mapper.ImConfigMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 发布器双快照契约：{@code im:config:all} 含全部启用行；{@code im:config:client} 仅含 scope∈{CLIENT,BOTH}，
 * scope=SERVER（含脏值/缺省）绝不进客户端快照。
 */
class ImConfigCacheServiceTest {

    private static ImConfigPo row(String key, String value, String scope) {
        ImConfigPo po = new ImConfigPo();
        po.setConfigKey(key);
        po.setConfigValue(value);
        po.setScope(scope);
        po.setEnabled(true);
        po.setDeleted(false);
        return po;
    }

    @Test
    @SuppressWarnings("unchecked")
    void clientSnapshotExcludesServerScopedRows() {
        ImConfigMapper mapper = mock(ImConfigMapper.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hash = mock(HashOperations.class);
        ValueOperations<String, String> value = mock(ValueOperations.class);
        Map<String, Map<Object, Object>> store = new HashMap<>(); // 模拟 Redis Hash 空间（含 staging→rename）

        when(mapper.selectList(any())).thenReturn(List.of(
                row("sms.channels", "{secret}", "SERVER"),      // 平台专用
                row("client.features", "{voice:true}", "CLIENT"), // 客户端专用
                row("msg.policy", "{maxLen:500}", "BOTH"),       // 共享
                row("legacy.noscope", "x", null)                 // 脏值缺省 → 视 SERVER
        ));
        when(redis.opsForHash()).thenReturn(hash);
        when(redis.opsForValue()).thenReturn(value);
        doAnswer(inv -> {
            store.computeIfAbsent(inv.getArgument(0), k -> new HashMap<>()).putAll(inv.getArgument(1));
            return null;
        }).when(hash).putAll(anyString(), any());
        doAnswer(inv -> {
            store.put(inv.getArgument(1), store.remove(inv.getArgument(0)));
            return null;
        }).when(redis).rename(anyString(), anyString());

        new ImConfigCacheService(mapper, redis).publish();

        Map<Object, Object> serverAll = store.getOrDefault(ImConfigCacheService.CONFIG_HASH, Map.of());
        Map<Object, Object> clientOnly = store.getOrDefault(ImConfigCacheService.CLIENT_CONFIG_HASH, Map.of());

        // 服务端全量：4 行全在
        assertThat(serverAll).containsOnlyKeys("sms.channels", "client.features", "msg.policy", "legacy.noscope");
        // 客户端子集：仅 CLIENT/BOTH，密钥类与脏值缺省绝不外泄
        assertThat(clientOnly).containsOnlyKeys("client.features", "msg.policy");
        assertThat(clientOnly).doesNotContainKey("sms.channels");
        assertThat(clientOnly).doesNotContainKey("legacy.noscope");
        assertThat(clientOnly.get("msg.policy")).isEqualTo("{maxLen:500}");
    }
}
