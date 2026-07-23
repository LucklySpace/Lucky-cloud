package com.xy.lucky.live.nacos;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.xy.lucky.live.constant.LogConstant;
import com.xy.lucky.live.utils.IPAddressUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * 把 Netty WebSocket 端口注册到 Nacos。
 *
 * <p>im-live 无 web server，Spring Boot 主实例注册的是 {@code server.port}（仅占位）；真正的
 * WS 信令端口(19100)由本服务用 Spring Cloud Alibaba 自动装配的 {@link NamingService} 额外注册为
 * 带 {@code netty=ws} 元数据的实例，供网关 {@code lb:ws://im-live} 路由。与 im-connect 同款。</p>
 */
@Slf4j(topic = LogConstant.NETTY)
@Component
public class NacosRegistrationService {

    private final NamingService namingService;
    private final NacosDiscoveryProperties nacosDiscoveryProperties;

    public NacosRegistrationService(NacosServiceManager nacosServiceManager,
                                    NacosDiscoveryProperties nacosDiscoveryProperties) {
        this.nacosDiscoveryProperties = nacosDiscoveryProperties;
        this.namingService = nacosServiceManager.getNamingService();
    }

    /** 注册 WebSocket 端口到 Nacos（元数据 netty=ws）。 */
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

        String serviceName = nacosDiscoveryProperties.getService();
        String groupName = nacosDiscoveryProperties.getGroup();

        String ip = nacosDiscoveryProperties.getIp();
        if (!StringUtils.hasText(ip)) {
            ip = IPAddressUtil.getLocalIp4Address();
        }
        String clusterName = nacosDiscoveryProperties.getClusterName();

        List<Instance> instances = new LinkedList<>();
        for (Integer port : ports) {
            if (port == null) {
                continue;
            }
            Instance instance = new Instance();
            instance.setIp(ip);
            instance.setPort(port);
            instance.setClusterName(clusterName);
            instance.setWeight(1.0);
            instance.setHealthy(true);

            Map<String, String> metadata = new HashMap<>();
            if (nacosDiscoveryProperties.getMetadata() != null) {
                metadata.putAll(nacosDiscoveryProperties.getMetadata());
            }
            metadata.put("netty", nettyType);
            metadata.put("protocol", nettyType);
            instance.setMetadata(metadata);

            instances.add(instance);
        }

        try {
            namingService.batchRegisterInstance(serviceName, groupName, instances);
            log.info("已注册 Netty 端口到 Nacos: service={}, group={}, ip={}, port={}, type={}",
                    serviceName, groupName, ip, ports, nettyType);
        } catch (Exception e) {
            log.error("注册 Netty 端口到 Nacos 失败, port={}, type={}", ports, nettyType, e);
        }
    }
}
