package com.xy.lucky.connect.nacos;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.utils.IPAddressUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Netty 端口注册到 Nacos 的统一服务
 * <p>
 * - 使用 Spring Cloud Alibaba 自动装配的 {@link NamingService}
 * - 按照 discovery 配置，将 TCP / WebSocket 端口注册为实例
 */
@Slf4j(topic = LogConstant.Nacos)
@Component
public class NacosRegistrationService {

    private final NamingService namingService;

    private final NacosDiscoveryProperties nacosDiscoveryProperties;

    private final ConcurrentMap<Integer, String> registeredPorts = new ConcurrentHashMap<>();

    public NacosRegistrationService(NacosServiceManager nacosServiceManager, NacosDiscoveryProperties nacosDiscoveryProperties) {
        this.nacosDiscoveryProperties = nacosDiscoveryProperties;
        this.namingService = nacosServiceManager.getNamingService();
    }

    /**
     * 注册 TCP 端口到 Nacos
     */
    public void registerTcpPorts(List<Integer> ports) {
        registerPorts(ports, "tcp");
    }

    /**
     * 注册 WebSocket 端口到 Nacos
     */
    public void registerWebsocketPorts(List<Integer> ports) {
        registerPorts(ports, "ws");
    }

    public void publishConnectionMetrics(Map<Integer, Integer> portConnections,
                                         int nodeConnections,
                                         int onlineUsers,
                                         long heartbeatTracked,
                                         int maxConnections) {
        if (registeredPorts.isEmpty() || !nacosDiscoveryProperties.isRegisterEnabled()) {
            return;
        }

        String serviceName = serviceName();
        String groupName = groupName();
        String ip = resolveIp();
        List<Instance> existingInstances = existingInstances(serviceName, groupName);
        List<Instance> updates = new ArrayList<>();
        long updatedAt = Instant.now().toEpochMilli();

        registeredPorts.entrySet().stream()
                .sorted(Comparator.comparingInt(Map.Entry::getKey))
                .forEach(entry -> {
                    int port = entry.getKey();
                    String protocol = entry.getValue();
                    Instance existing = findExisting(existingInstances, ip, port);
                    Instance instance = buildInstance(ip, port, protocol, existing);
                    Map<String, String> metadata = new HashMap<>(metadataOf(instance));
                    metadata.put("connections", String.valueOf(Math.max(0, portConnections.getOrDefault(port, 0))));
                    metadata.put("connection", metadata.get("connections"));
                    metadata.put("nodeConnections", String.valueOf(Math.max(0, nodeConnections)));
                    metadata.put("onlineUsers", String.valueOf(Math.max(0, onlineUsers)));
                    metadata.put("heartbeatTracked", String.valueOf(Math.max(0L, heartbeatTracked)));
                    metadata.put("maxConnections", String.valueOf(Math.max(0, maxConnections)));
                    metadata.put("connectMetricVersion", "1");
                    metadata.put("metricUpdatedAt", String.valueOf(updatedAt));
                    instance.setMetadata(metadata);
                    updates.add(instance);
                });

        try {
            namingService.batchRegisterInstance(serviceName, groupName, updates);
            log.debug("已刷新 Nacos 长连接统计: service={}, group={}, ip={}, ports={}, nodeConnections={}, onlineUsers={}",
                    serviceName, groupName, ip, registeredPorts.keySet(), nodeConnections, onlineUsers);
        } catch (Exception e) {
            log.warn("刷新 Nacos 长连接统计失败: service={}, group={}, ip={}, ports={}",
                    serviceName, groupName, ip, registeredPorts.keySet(), e);
        }
    }

    private void registerPorts(List<Integer> ports, String nettyType) {
        if (CollectionUtils.isEmpty(ports)) {
            return;
        }
        if (!nacosDiscoveryProperties.isRegisterEnabled()) {
            log.info("Nacos 服务发现未启用，跳过 Netty 端口注册");
            return;
        }

        String serviceName = serviceName();
        String groupName = groupName();
        String ip = resolveIp();

        List<Instance> instances = new LinkedList<>();

        for (Integer port : ports) {
            if (port == null) {
                continue;
            }

            instances.add(buildInstance(ip, port, nettyType, null));
        }

        try {
            namingService.batchRegisterInstance(serviceName, groupName, instances);
            instances.forEach(instance -> registeredPorts.put(instance.getPort(), nettyType));
            log.info("已注册 Netty 端口到 Nacos: service={}, group={}, ip={}, port={}, type={}",
                    serviceName, groupName, ip, ports, nettyType);
        } catch (Exception e) {
            log.error("注册 Netty 端口到 Nacos 失败, port={}, type={}", ports, nettyType, e);
        }
    }

    private Instance buildInstance(String ip, int port, String nettyType, Instance existing) {
        Instance instance = new Instance();
        instance.setIp(ip);
        instance.setPort(port);
        instance.setClusterName(existing != null && StringUtils.hasText(existing.getClusterName())
                ? existing.getClusterName()
                : nacosDiscoveryProperties.getClusterName());
        instance.setWeight(existing == null ? 1.0 : existing.getWeight());
        instance.setHealthy(existing == null || existing.isHealthy());
        instance.setEnabled(existing == null || existing.isEnabled());
        instance.setEphemeral(existing == null || existing.isEphemeral());

        Map<String, String> metadata = new HashMap<>();
        if (existing != null && existing.getMetadata() != null) {
            metadata.putAll(existing.getMetadata());
        } else if (nacosDiscoveryProperties.getMetadata() != null) {
            metadata.putAll(nacosDiscoveryProperties.getMetadata());
        }
        metadata.put("netty", nettyType);
        metadata.put("protocol", nettyType);
        instance.setMetadata(metadata);
        return instance;
    }

    private List<Instance> existingInstances(String serviceName, String groupName) {
        try {
            List<Instance> instances = namingService.getAllInstances(serviceName, groupName, false);
            return instances == null ? List.of() : instances;
        } catch (Exception e) {
            log.debug("读取 Nacos 已注册实例失败，将按当前配置刷新 metadata: service={}, group={}", serviceName, groupName, e);
            return List.of();
        }
    }

    private Instance findExisting(List<Instance> instances, String ip, int port) {
        return instances.stream()
                .filter(instance -> port == instance.getPort() && ip.equals(instance.getIp()))
                .findFirst()
                .orElse(null);
    }

    private Map<String, String> metadataOf(Instance instance) {
        return instance.getMetadata() == null ? Map.of() : instance.getMetadata();
    }

    private String serviceName() {
        return nacosDiscoveryProperties.getService();
    }

    private String groupName() {
        return StringUtils.hasText(nacosDiscoveryProperties.getGroup())
                ? nacosDiscoveryProperties.getGroup()
                : "DEFAULT_GROUP";
    }

    private String resolveIp() {
        String ip = nacosDiscoveryProperties.getIp();
        return StringUtils.hasText(ip) ? ip : IPAddressUtil.getLocalIp4Address();
    }
}
