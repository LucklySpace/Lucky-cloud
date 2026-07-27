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

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    private static final Set<String> DYNAMIC_METADATA_KEYS = Set.of(
            "connection",
            "connections",
            "nodeConnections",
            "onlineUsers",
            "heartbeatTracked",
            "maxConnections",
            "connectMetricVersion",
            "metricUpdatedAt"
    );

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
        DYNAMIC_METADATA_KEYS.forEach(metadata::remove);
        metadata.put("netty", nettyType);
        metadata.put("protocol", nettyType);
        instance.setMetadata(metadata);
        return instance;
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
