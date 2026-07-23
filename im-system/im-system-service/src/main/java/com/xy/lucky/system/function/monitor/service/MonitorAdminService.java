package com.xy.lucky.system.function.monitor.service;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.monitor.dto.MonitorOverviewVo;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceEnabledRequest;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceKeyRequest;
import com.xy.lucky.system.function.monitor.dto.ServiceInstancePageQuery;
import com.xy.lucky.system.function.monitor.dto.ServiceHealthVo;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 集群/长连接健康监控。
 * <p>
 * 服务、节点、健康状态与连接数均来源于 Nacos 注册中心，不主动探测业务节点。
 * 这样可以避免大集群下管理页刷新触发探测风暴，也避免跨服务端口、鉴权和网络分区带来的误判。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonitorAdminService {

    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";

    private final NacosServiceManager nacosServiceManager;
    private final NacosDiscoveryProperties nacosDiscoveryProperties;

    @Value("${lucky.im.system.monitor.cache-ttl-ms:3000}")
    private long cacheTtlMs;

    private volatile List<ServiceHealthVo> cachedServices;
    private volatile long cachedServicesAt;

    public List<ServiceHealthVo> services() {
        long now = System.currentTimeMillis();
        List<ServiceHealthVo> cached = cachedServices;
        if (cached != null && now - cachedServicesAt < cacheTtlMs) {
            return cached;
        }
        synchronized (this) {
            cached = cachedServices;
            now = System.currentTimeMillis();
            if (cached != null && now - cachedServicesAt < cacheTtlMs) {
                return cached;
            }
            List<ServiceHealthVo> services = loadServices();
            cachedServices = services;
            cachedServicesAt = now;
            return services;
        }
    }

    private List<ServiceHealthVo> loadServices() {
        List<ServiceHealthVo> result = new ArrayList<>();
        for (String name : serviceNames()) {
            List<Instance> instances = instancesOf(name);
            int connections = instances.stream().mapToInt(this::metadataConnections).sum();
            String status = serviceStatus(instances);
            result.add(new ServiceHealthVo(name, instances.size(), connections, status, List.of()));
        }
        return List.copyOf(result);
    }

    public Page<ServiceInstanceVo> pageInstances(ServiceInstancePageQuery query) {
        List<ServiceInstanceVo> all = instancesOf(query.service()).stream()
                .map(instance -> instanceVo(instance, instanceStatus(instance), isConnect(query.service()) ? metadataConnections(instance) : null))
                .toList();
        long start = Math.max(0, (query.current() - 1) * query.size());
        long end = Math.min(all.size(), start + query.size());
        List<ServiceInstanceVo> records = start >= all.size() ? List.of() : all.subList((int) start, (int) end);
        Page<ServiceInstanceVo> page = query.toPage();
        page.setTotal(all.size());
        page.setRecords(records);
        return page;
    }

    public MonitorOverviewVo overview() {
        List<ServiceHealthVo> services = services();
        int instanceCount = services.stream().mapToInt(ServiceHealthVo::instanceCount).sum();
        int connectNodes = services.stream()
                .filter(service -> isConnect(service.service()))
                .mapToInt(ServiceHealthVo::instanceCount)
                .sum();
        int connections = services.stream()
                .filter(service -> isConnect(service.service()))
                .mapToInt(ServiceHealthVo::connections)
                .sum();
        return new MonitorOverviewVo(services.size(), instanceCount, connectNodes, connections);
    }

    public ServiceInstanceVo setEnabled(ServiceInstanceEnabledRequest request) {
        Instance instance = requireInstance(request.service(), request.host(), request.port());
        instance.setEnabled(Boolean.TRUE.equals(request.enabled()));
        registerInstance(request.service(), instance);
        invalidateCache();
        return instanceVo(instance, instanceStatus(instance), isConnect(request.service()) ? metadataConnections(instance) : null);
    }

    public boolean deregister(ServiceInstanceKeyRequest request) {
        Instance instance = requireInstance(request.service(), request.host(), request.port());
        try {
            namingService().deregisterInstance(request.service(), groupName(), instance);
            invalidateCache();
            return true;
        } catch (NacosException e) {
            throw new IllegalStateException("注销服务实例失败: " + e.getErrMsg(), e);
        }
    }

    private ServiceInstanceVo instanceVo(Instance instance, String status, Integer connections) {
        return new ServiceInstanceVo(
                instance.getIp(),
                instance.getPort(),
                isSecure(instance),
                status,
                connections,
                instance.isEnabled(),
                instance.getWeight(),
                instance.getClusterName(),
                instance.isEphemeral(),
                instance.getMetadata());
    }

    /** 存在任一启用且健康实例即视为服务在线；无实例或全部摘除/不健康则判为下线。 */
    private String serviceStatus(List<Instance> instances) {
        if (instances.isEmpty()) {
            return STATUS_DOWN;
        }
        boolean anyAlive = instances.stream().anyMatch(instance -> instance.isEnabled() && instance.isHealthy());
        return anyAlive ? STATUS_UP : STATUS_DOWN;
    }

    private boolean isConnect(String name) {
        return name != null && name.toLowerCase().contains("connect");
    }

    private boolean isSecure(Instance instance) {
        return Boolean.parseBoolean(metadata(instance).getOrDefault("secure", "false"));
    }

    private String instanceStatus(Instance instance) {
        if (!instance.isEnabled() || !instance.isHealthy()) {
            return STATUS_DOWN;
        }
        return STATUS_UP;
    }

    private List<String> serviceNames() {
        try {
            List<String> names = new ArrayList<>();
            int pageNo = 1;
            int pageSize = 200;
            while (true) {
                ListView<String> view = namingService().getServicesOfServer(pageNo, pageSize, groupName());
                List<String> pageData = view == null || view.getData() == null ? List.of() : view.getData();
                names.addAll(pageData);
                if (pageData.size() < pageSize || names.size() >= (view == null ? 0 : view.getCount())) {
                    break;
                }
                pageNo++;
            }
            return names.stream().distinct().sorted(Comparator.naturalOrder()).toList();
        } catch (Exception e) {
            log.warn("读取注册中心服务列表失败", e);
            return List.of();
        }
    }

    private List<Instance> instancesOf(String name) {
        try {
            List<Instance> instances = namingService().getAllInstances(name, groupName(), false);
            return instances == null ? List.of() : instances;
        } catch (Exception e) {
            log.warn("读取服务实例失败: {}", name, e);
            return List.of();
        }
    }

    private int metadataConnections(Instance instance) {
        Map<String, String> metadata = metadata(instance);
        return parseNonNegativeInt(metadata.getOrDefault("connections", metadata.get("connection")));
    }

    private int parseNonNegativeInt(String value) {
        if (!StringUtils.hasText(value)) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private Map<String, String> metadata(Instance instance) {
        return instance.getMetadata() == null ? Map.of() : instance.getMetadata();
    }

    private Instance requireInstance(String service, String host, int port) {
        return instancesOf(service).stream()
                .filter(instance -> Objects.equals(instance.getIp(), host) && instance.getPort() == port)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("服务实例不存在: " + service + " " + host + ":" + port));
    }

    private void registerInstance(String service, Instance instance) {
        try {
            namingService().registerInstance(service, groupName(), instance);
        } catch (NacosException e) {
            throw new IllegalStateException("更新服务实例失败: " + e.getErrMsg(), e);
        }
    }

    private NamingService namingService() {
        return nacosServiceManager.getNamingService();
    }

    private void invalidateCache() {
        cachedServices = null;
        cachedServicesAt = 0L;
    }

    private String groupName() {
        return StringUtils.hasText(nacosDiscoveryProperties.getGroup())
                ? nacosDiscoveryProperties.getGroup()
                : "DEFAULT_GROUP";
    }

}
