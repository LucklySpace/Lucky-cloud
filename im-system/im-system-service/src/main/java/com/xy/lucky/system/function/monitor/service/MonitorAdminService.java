package com.xy.lucky.system.function.monitor.service;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 集群/长连接健康监控。
 * <p>
 * 服务、节点与健康状态来源于 Nacos 注册中心；im-connect 的连接数来源于节点本地 /health 短缓存采样。
 * 连接数属于高频运行指标，不写入 Nacos metadata，避免注册中心被指标刷新拖慢。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonitorAdminService {

    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";

    private final NacosServiceManager nacosServiceManager;
    private final NacosDiscoveryProperties nacosDiscoveryProperties;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(500))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @Value("${lucky.im.system.monitor.cache-ttl-ms:3000}")
    private long cacheTtlMs;

    @Value("${lucky.im.system.monitor.connect-health.enabled:true}")
    private boolean connectHealthEnabled;

    @Value("${lucky.im.system.monitor.connect-health.timeout-ms:500}")
    private int connectHealthTimeoutMs;

    @Value("${lucky.im.system.monitor.connect-health.cache-ttl-ms:2000}")
    private long connectHealthCacheTtlMs;

    private volatile List<ServiceHealthVo> cachedServices;
    private volatile long cachedServicesAt;
    private final ConcurrentMap<InstanceKey, CachedConnections> connectHealthCache = new ConcurrentHashMap<>();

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
            int connections = isConnect(name)
                    ? instances.stream().mapToInt(instance -> connectionsOf(instance, 0)).sum()
                    : 0;
            String status = serviceStatus(instances);
            result.add(new ServiceHealthVo(name, instances.size(), connections, status, List.of()));
        }
        return List.copyOf(result);
    }

    public Page<ServiceInstanceVo> pageInstances(ServiceInstancePageQuery query) {
        List<ServiceInstanceVo> all = instancesOf(query.service()).stream()
                .map(instance -> instanceVo(instance, instanceStatus(instance),
                        isConnect(query.service()) ? connectionsOf(instance, null) : null))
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
        return instanceVo(instance, instanceStatus(instance), isConnect(request.service()) ? connectionsOf(instance, null) : null);
    }

    public boolean deregister(ServiceInstanceKeyRequest request) {
        Instance instance = requireInstance(request.service(), request.host(), request.port());
        try {
            namingService().deregisterInstance(request.service(), groupName(), instance);
            invalidateCache();
            log.info("服务实例注销完成: event=system.monitor action=deregister status=success service={} host={} port={}",
                    request.service(), request.host(), request.port());
            return true;
        } catch (NacosException e) {
            log.warn("服务实例注销失败: event=system.monitor action=deregister status=failed service={} host={} port={} reason={}",
                    request.service(), request.host(), request.port(), e.getErrMsg(), e);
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
            log.warn("读取注册中心服务列表失败: event=system.monitor action=list-services status=degraded group={} reason={}",
                    groupName(), e.getMessage(), e);
            return List.of();
        }
    }

    private List<Instance> instancesOf(String name) {
        try {
            List<Instance> instances = namingService().getAllInstances(name, groupName(), false);
            return instances == null ? List.of() : instances;
        } catch (Exception e) {
            log.warn("读取服务实例失败: event=system.monitor action=list-instances status=degraded service={} group={} reason={}",
                    name, groupName(), e.getMessage(), e);
            return List.of();
        }
    }

    private Integer connectionsOf(Instance instance, Integer fallback) {
        if (!connectHealthEnabled || instance == null || !instance.isEnabled()) {
            return fallback;
        }
        InstanceKey key = new InstanceKey(instance.getIp(), instance.getPort());
        long now = System.currentTimeMillis();
        CachedConnections cached = connectHealthCache.get(key);
        if (cached != null && now - cached.cachedAt < connectHealthCacheTtlMs) {
            return cached.connections;
        }
        try {
            URI uri = URI.create((isSecure(instance) ? "https" : "http") + "://" + instance.getIp() + ":" + instance.getPort() + "/health");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMillis(Math.max(100, connectHealthTimeoutMs)))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return cached == null ? fallback : cached.connections;
            }
            JsonNode root = objectMapper.readTree(response.body());
            int connections = Math.max(0, root.path("connections").asInt(0));
            connectHealthCache.put(key, new CachedConnections(connections, now));
            return connections;
        } catch (Exception e) {
            log.debug("读取 im-connect 节点连接数失败: event=system.monitor action=read-connect-health status=degraded host={} port={} reason={}",
                    instance.getIp(), instance.getPort(), e.getMessage(), e);
            return cached == null ? fallback : cached.connections;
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
            log.info("服务实例状态更新完成: event=system.monitor action=register-instance status=success service={} host={} port={} enabled={} weight={}",
                    service, instance.getIp(), instance.getPort(), instance.isEnabled(), instance.getWeight());
        } catch (NacosException e) {
            log.warn("服务实例状态更新失败: event=system.monitor action=register-instance status=failed service={} host={} port={} reason={}",
                    service, instance.getIp(), instance.getPort(), e.getErrMsg(), e);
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

    private record InstanceKey(String host, int port) {
    }

    private record CachedConnections(int connections, long cachedAt) {
    }

}
