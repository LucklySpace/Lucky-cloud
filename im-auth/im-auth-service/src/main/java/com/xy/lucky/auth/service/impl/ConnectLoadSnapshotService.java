package com.xy.lucky.auth.service.impl;

import com.xy.lucky.core.constants.NacosMetadataConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 批量读取 Connect 节点负载快照，并合并到本轮不可变服务实例视图。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConnectLoadSnapshotService {

    private final StringRedisTemplate redisTemplate;

    public List<ServiceInstance> enrich(List<ServiceInstance> instances) {
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        LinkedHashMap<String, String> keysByBroker = new LinkedHashMap<>();
        for (ServiceInstance instance : instances) {
            String brokerId = instance.getMetadata().get(NacosMetadataConstants.BROKER_ID);
            if (StringUtils.hasText(brokerId)) {
                keysByBroker.putIfAbsent(brokerId,
                        NacosMetadataConstants.CONNECT_LOAD_KEY_PREFIX + brokerId);
            }
        }
        if (keysByBroker.isEmpty()) {
            return List.copyOf(instances);
        }

        try {
            List<String> keys = new ArrayList<>(keysByBroker.values());
            List<String> values = redisTemplate.opsForValue().multiGet(keys);
            Map<String, String> loadsByBroker = new HashMap<>();
            int valueCount = values == null ? 0 : values.size();
            List<String> brokers = new ArrayList<>(keysByBroker.keySet());
            for (int i = 0; i < Math.min(brokers.size(), valueCount); i++) {
                if (StringUtils.hasText(values.get(i))) {
                    loadsByBroker.put(brokers.get(i), values.get(i));
                }
            }
            return instances.stream().map(instance -> withLoad(instance,
                    loadsByBroker.get(instance.getMetadata().get(NacosMetadataConstants.BROKER_ID)))).toList();
        } catch (Exception ex) {
            log.warn("读取 Connect 负载快照失败，继续使用 HRW 路由: reason={}", ex.getMessage());
            return List.copyOf(instances);
        }
    }

    private static ServiceInstance withLoad(ServiceInstance source, String snapshot) {
        if (!StringUtils.hasText(snapshot)) {
            return source;
        }
        String[] parts = snapshot.split(":", 2);
        if (parts.length != 2) {
            return source;
        }
        Map<String, String> metadata = new HashMap<>(source.getMetadata());
        metadata.put(NacosMetadataConstants.CONNECTION_COUNT, parts[0]);
        metadata.put(NacosMetadataConstants.MAX_CONNECTIONS, parts[1]);
        return new DefaultServiceInstance(source.getInstanceId(), source.getServiceId(),
                source.getHost(), source.getPort(), source.isSecure(), metadata);
    }
}
