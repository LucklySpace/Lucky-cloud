package com.xy.lucky.gateway.config;

import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.config.listener.Listener;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.cloud.gateway.filter.FilterDefinition;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;
import org.yaml.snakeyaml.Yaml;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Nacos-backed route repository with a last-known-good snapshot.
 *
 * <p>A transient configuration-center failure must never replace working routes with an empty
 * route table. A new snapshot is published only after the whole document has been parsed and
 * validated.</p>
 */
@Slf4j
@Component
public class CachedRouteRepository implements RouteDefinitionRepository {

    private static final Duration MINIMUM_TIMEOUT = Duration.ofSeconds(1);

    private final Yaml yaml = new Yaml();
    private final AtomicBoolean listenerRegistered = new AtomicBoolean();
    private final AtomicReference<List<RouteDefinition>> routeSnapshot = new AtomicReference<>();
    private final ExecutorService listenerExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "nacos-route-listener");
        thread.setDaemon(true);
        return thread;
    });
    private final NacosConfigManager nacosConfigManager;
    private final ApplicationEventPublisher eventPublisher;
    private final GatewayRouteProperties properties;

    public CachedRouteRepository(NacosConfigManager nacosConfigManager,
                                 ApplicationEventPublisher eventPublisher,
                                 GatewayRouteProperties properties) {
        this.nacosConfigManager = nacosConfigManager;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    @Override
    public Flux<RouteDefinition> getRouteDefinitions() {
        List<RouteDefinition> routes = routeSnapshot.get();
        if (routes != null) {
            return Flux.fromIterable(routes);
        }
        Duration timeout = Duration.ofMillis(Math.max(MINIMUM_TIMEOUT.toMillis(), properties.getTimeoutMs()));
        return Mono.fromCallable(this::loadInitialSnapshot)
                .subscribeOn(Schedulers.boundedElastic())
                .timeout(timeout)
                .onErrorResume(error -> {
                    log.error("网关路由初始化失败: event=gateway.route action=initialize status=failed reason={}",
                            error.getMessage(), error);
                    return Mono.just(Collections.emptyList());
                })
                .flatMapMany(Flux::fromIterable);
    }

    @PostConstruct
    void registerNacosListener() {
        if (nacosConfigManager == null || !listenerRegistered.compareAndSet(false, true)) {
            return;
        }
        try {
            ConfigService configService = nacosConfigManager.getConfigService();
            if (configService == null) {
                log.warn("网关路由监听未注册: event=gateway.route action=register-listener status=skipped reason=config-service-missing");
                return;
            }
            configService.addListener(properties.getDataId(), properties.getGroup(), new Listener() {
                @Override
                public Executor getExecutor() {
                    return listenerExecutor;
                }

                @Override
                public void receiveConfigInfo(String configInfo) {
                    refreshSnapshot(configInfo);
                }
            });
            log.info("网关路由监听已注册: event=gateway.route action=register-listener status=success dataId={} group={}",
                    properties.getDataId(), properties.getGroup());
        } catch (Exception error) {
            listenerRegistered.set(false);
            log.error("网关路由监听注册失败: event=gateway.route action=register-listener status=failed dataId={} group={} reason={}",
                    properties.getDataId(), properties.getGroup(), error.getMessage(), error);
        }
    }

    @PreDestroy
    void shutdownListenerExecutor() {
        listenerExecutor.shutdownNow();
    }

    private List<RouteDefinition> loadInitialSnapshot() {
        List<RouteDefinition> routes = loadFromNacos();
        if (routes.isEmpty()) {
            routes = loadFromClasspath();
        }
        if (routes.isEmpty()) {
            log.error("网关无可用路由: event=gateway.route action=initialize status=empty dataId={} group={}",
                    properties.getDataId(), properties.getGroup());
            return Collections.emptyList();
        }
        replaceSnapshot(routes, false);
        return routes;
    }

    private List<RouteDefinition> loadFromNacos() {
        if (nacosConfigManager == null) {
            return Collections.emptyList();
        }
        try {
            ConfigService configService = nacosConfigManager.getConfigService();
            if (configService == null) {
                return Collections.emptyList();
            }
            String config = configService.getConfig(
                    properties.getDataId(), properties.getGroup(), properties.getTimeoutMs());
            return parseYamlToRoutes(config);
        } catch (Exception error) {
            log.warn("Nacos 路由读取失败，使用本地或最近快照: event=gateway.route action=load-nacos status=degraded dataId={} reason={}",
                    properties.getDataId(), error.getMessage());
            return Collections.emptyList();
        }
    }

    private void refreshSnapshot(String configInfo) {
        try {
            List<RouteDefinition> routes = StringUtils.hasText(configInfo)
                    ? parseYamlToRoutes(configInfo)
                    : loadFromClasspath();
            if (routes.isEmpty()) {
                log.error("拒绝空路由覆盖最近快照: event=gateway.route action=refresh status=rejected dataId={}",
                        properties.getDataId());
                return;
            }
            replaceSnapshot(routes, true);
        } catch (RuntimeException error) {
            log.error("拒绝非法路由配置: event=gateway.route action=refresh status=rejected dataId={} reason={}",
                    properties.getDataId(), error.getMessage(), error);
        }
    }

    private void replaceSnapshot(List<RouteDefinition> routes, boolean publishRefresh) {
        List<RouteDefinition> immutableRoutes = List.copyOf(routes);
        routeSnapshot.set(immutableRoutes);
        if (publishRefresh) {
            eventPublisher.publishEvent(new RefreshRoutesEvent(this));
        }
        log.info("网关路由快照已更新: event=gateway.route action=replace-snapshot status=success routeCount={}",
                immutableRoutes.size());
    }

    @SuppressWarnings("unchecked")
    List<RouteDefinition> parseYamlToRoutes(String content) {
        if (!StringUtils.hasText(content)) {
            return Collections.emptyList();
        }
        Object document = yaml.load(content);
        if (!(document instanceof Map<?, ?> root)) {
            throw new IllegalArgumentException("路由配置顶层必须是对象");
        }
        Map<String, Object> webflux = nestedMap(
                (Map<String, Object>) root, "spring", "cloud", "gateway", "server", "webflux");
        if (webflux == null || !(webflux.get("routes") instanceof List<?> routeEntries)) {
            throw new IllegalArgumentException("路由配置缺少 spring.cloud.gateway.server.webflux.routes");
        }

        Map<String, RouteDefinition> routes = new LinkedHashMap<>();
        for (Object routeEntry : routeEntries) {
            if (!(routeEntry instanceof Map<?, ?> routeMap)) {
                throw new IllegalArgumentException("路由条目必须是对象");
            }
            RouteDefinition route = toRouteDefinition((Map<String, Object>) routeMap);
            if (routes.putIfAbsent(route.getId(), route) != null) {
                throw new IllegalArgumentException("路由 ID 重复：" + route.getId());
            }
        }
        return new ArrayList<>(routes.values());
    }

    private RouteDefinition toRouteDefinition(Map<String, Object> source) {
        String id = stringValue(source.get("id"));
        String uriValue = stringValue(source.get("uri"));
        if (!StringUtils.hasText(id) || !StringUtils.hasText(uriValue)) {
            throw new IllegalArgumentException("路由 id 和 uri 不能为空");
        }

        RouteDefinition route = new RouteDefinition();
        route.setId(id);
        try {
            route.setUri(URI.create(uriValue));
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("路由 URI 非法：" + id, error);
        }
        route.setPredicates(parsePredicates(listValue(source.get("predicates"))));
        route.setFilters(parseFilters(listValue(source.get("filters"))));
        if (source.get("metadata") instanceof Map<?, ?> metadata) {
            route.setMetadata(stringObjectMap(metadata));
        }
        if (source.get("order") != null) {
            try {
                route.setOrder(Integer.parseInt(String.valueOf(source.get("order"))));
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("路由 order 必须是整数：" + id, error);
            }
        }
        return route;
    }

    private List<PredicateDefinition> parsePredicates(List<?> entries) {
        if (entries == null) {
            return Collections.emptyList();
        }
        return entries.stream().map(this::toPredicate).toList();
    }

    private List<FilterDefinition> parseFilters(List<?> entries) {
        if (entries == null) {
            return Collections.emptyList();
        }
        return entries.stream().map(this::toFilter).toList();
    }

    private PredicateDefinition toPredicate(Object entry) {
        NamedArguments named = parseNamedArguments(entry, "断言");
        PredicateDefinition predicate = new PredicateDefinition();
        predicate.setName(named.name());
        predicate.setArgs(named.arguments());
        return predicate;
    }

    private FilterDefinition toFilter(Object entry) {
        NamedArguments named = parseNamedArguments(entry, "过滤器");
        FilterDefinition filter = new FilterDefinition();
        filter.setName(named.name());
        filter.setArgs(named.arguments());
        return filter;
    }

    private NamedArguments parseNamedArguments(Object entry, String entryName) {
        if (entry instanceof String shortcut) {
            String[] parts = shortcut.split("=", 2);
            String name = parts[0].trim();
            if (!StringUtils.hasText(name)) {
                throw new IllegalArgumentException(entryName + "名称不能为空");
            }
            return new NamedArguments(name, parts.length == 1
                    ? Collections.emptyMap()
                    : shortcutArguments(parts[1]));
        }
        if (!(entry instanceof Map<?, ?> source) || source.isEmpty()) {
            throw new IllegalArgumentException(entryName + "配置必须是字符串或对象");
        }
        if (source.containsKey("name")) {
            String name = stringValue(source.get("name"));
            if (!StringUtils.hasText(name)) {
                throw new IllegalArgumentException(entryName + "名称不能为空");
            }
            return new NamedArguments(name, parseArguments(source.get("args")));
        }
        Map.Entry<?, ?> first = source.entrySet().iterator().next();
        return new NamedArguments(String.valueOf(first.getKey()), parseArguments(first.getValue()));
    }

    private Map<String, String> shortcutArguments(String value) {
        String[] values = value.split(",");
        Map<String, String> arguments = new LinkedHashMap<>();
        for (int index = 0; index < values.length; index++) {
            arguments.put("_genkey_" + index, values[index].trim());
        }
        return arguments;
    }

    private Map<String, String> parseArguments(Object value) {
        if (value == null) {
            return Collections.emptyMap();
        }
        if (value instanceof String shortcut) {
            return shortcutArguments(shortcut);
        }
        if (value instanceof List<?> values) {
            Map<String, String> arguments = new LinkedHashMap<>();
            for (int index = 0; index < values.size(); index++) {
                arguments.put("_genkey_" + index, String.valueOf(values.get(index)));
            }
            return arguments;
        }
        if (value instanceof Map<?, ?> values) {
            Map<String, String> arguments = new LinkedHashMap<>();
            values.forEach((key, item) -> {
                if (key != null && item != null) {
                    arguments.put(String.valueOf(key), String.valueOf(item));
                }
            });
            return arguments;
        }
        return Map.of("_genkey_0", String.valueOf(value));
    }

    private List<RouteDefinition> loadFromClasspath() {
        ClassPathResource resource = new ClassPathResource(properties.getDataId());
        if (!resource.exists()) {
            log.warn("本地路由文件不存在: event=gateway.route action=load-classpath status=missing resource={}",
                    properties.getDataId());
            return Collections.emptyList();
        }
        try (InputStream input = resource.getInputStream()) {
            String content = StreamUtils.copyToString(input, StandardCharsets.UTF_8);
            return parseYamlToRoutes(content);
        } catch (Exception error) {
            log.error("本地路由加载失败: event=gateway.route action=load-classpath status=failed resource={} reason={}",
                    properties.getDataId(), error.getMessage(), error);
            return Collections.emptyList();
        }
    }

    @Override
    public Mono<Void> save(Mono<RouteDefinition> route) {
        return Mono.error(new UnsupportedOperationException("路由只能通过 Nacos 配置发布"));
    }

    @Override
    public Mono<Void> delete(Mono<String> routeId) {
        return Mono.error(new UnsupportedOperationException("路由只能通过 Nacos 配置发布"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> nestedMap(Map<String, Object> root, String... keys) {
        Map<String, Object> current = root;
        for (String key : keys) {
            Object child = current.get(key);
            if (!(child instanceof Map<?, ?> childMap)) {
                return null;
            }
            current = (Map<String, Object>) childMap;
        }
        return current;
    }

    private Map<String, Object> stringObjectMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private List<?> listValue(Object value) {
        return value instanceof List<?> list ? list : null;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private record NamedArguments(String name, Map<String, String> arguments) {
        private NamedArguments {
            Objects.requireNonNull(name);
            arguments = Map.copyOf(arguments);
        }
    }
}
