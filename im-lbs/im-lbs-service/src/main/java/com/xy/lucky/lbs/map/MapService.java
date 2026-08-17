package com.xy.lucky.lbs.map;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.lbs.exception.LbsException;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 地图能力编排:按运行时配置选首选供应商,未配置/失败自动降级到可用兜底。
 *
 * <p>选择规则:配置的 {@code provider} 可用则首选;否则按注册序取第一个可用(实践上即
 * amap 缺 key 时落到 osm)。单次调用失败即转兜底供应商重试一次——地图查询幂等,
 * 重试无副作用;两者都失败才抛错。
 */
@Slf4j
@Service
public class MapService {

    private final MapRuntimeConfig config;
    private final ResilientCallExecutor resilientCallExecutor;
    private final Map<String, MapProvider> providers;

    public MapService(MapRuntimeConfig config,
                      ResilientCallExecutor resilientCallExecutor,
                      List<MapProvider> providerList) {
        this.config = config;
        this.resilientCallExecutor = resilientCallExecutor;
        this.providers = providerList.stream().collect(Collectors.toMap(
                MapProvider::name, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @PostConstruct
    void logProviders() {
        String configured = providers.values().stream()
                .filter(MapProvider::isConfigured)
                .map(MapProvider::name)
                .collect(Collectors.joining(","));
        log.info("地图供应商就绪: 已注册=[{}], 可用=[{}], 首选={}",
                String.join(",", providers.keySet()), configured, config.provider());
    }

    public MapProvider.RegeoResult regeo(double lat, double lng) {
        return call(p -> p.regeo(lat, lng), "regeo");
    }

    public List<MapProvider.PoiItem> searchAround(double lat, double lng, String keyword, int page, int pageSize) {
        return call(p -> p.searchAround(lat, lng, keyword, page, clamp(pageSize)), "around");
    }

    public List<MapProvider.PoiItem> searchByKeyword(String keyword, String city, int page, int pageSize) {
        return call(p -> p.searchByKeyword(keyword, city, page, clamp(pageSize)), "search");
    }

    /** 静态图:仅首选供应商(降级供应商无此能力时返回 null → 404,客户端瓦片渲染)。 */
    public byte[] staticMap(double lat, double lng, int zoom, int width, int height) {
        MapProvider provider = pickPrimary();
        try {
            return invoke(provider, p -> p.staticMap(lat, lng,
                    Math.min(Math.max(zoom, 3), 18),
                    Math.min(Math.max(width, 64), 1024),
                    Math.min(Math.max(height, 64), 1024)));
        } catch (MapProvider.MapProviderException | CallNotPermittedException | BulkheadFullException e) {
            log.warn("静态图获取失败: provider={}, reason={}", provider.name(), failureReason(e));
            return null;
        }
    }

    private interface Call<T> {
        T apply(MapProvider provider) throws MapProvider.MapProviderException;
    }

    private <T> T call(Call<T> fn, String op) {
        MapProvider primary = pickPrimary();
        try {
            return invoke(primary, fn);
        } catch (MapProvider.MapProviderException | CallNotPermittedException | BulkheadFullException e) {
            log.warn("地图供应商失败,转兜底: op={}, provider={}, reason={}",
                    op, primary.name(), failureReason(e));
        }
        for (MapProvider fallback : providers.values()) {
            if (fallback == primary || !fallback.isConfigured()) {
                continue;
            }
            try {
                return invoke(fallback, fn);
            } catch (MapProvider.MapProviderException | CallNotPermittedException | BulkheadFullException e) {
                log.warn("兜底供应商亦失败: op={}, provider={}, reason={}",
                        op, fallback.name(), failureReason(e));
            }
        }
        throw new LbsException(ResultCode.LBS_ERROR, "地图服务不可用");
    }

    private <T> T invoke(MapProvider provider, Call<T> call) throws MapProvider.MapProviderException {
        try {
            return resilientCallExecutor.execute("map-" + provider.name(), () -> call.apply(provider));
        } catch (MapProvider.MapProviderException e) {
            throw e;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("unexpected map provider exception", e);
        }
    }

    private static String failureReason(Exception exception) {
        if (exception instanceof CallNotPermittedException) {
            return "circuit-open";
        }
        if (exception instanceof BulkheadFullException) {
            return "bulkhead-full";
        }
        return exception.getMessage();
    }

    private MapProvider pickPrimary() {
        MapProvider preferred = providers.get(config.provider());
        if (preferred != null && preferred.isConfigured()) {
            return preferred;
        }
        return providers.values().stream()
                .filter(MapProvider::isConfigured)
                .findFirst()
                .orElseThrow(() -> new LbsException(ResultCode.LBS_ERROR, "无可用地图供应商"));
    }

    private static int clamp(int pageSize) {
        return Math.min(Math.max(pageSize, 1), 50);
    }
}
