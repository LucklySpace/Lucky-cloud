package com.xy.lucky.lbs.map;

import com.xy.lucky.lbs.exception.LbsException;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 地图编排:首选供应商 / 缺 key 自动降级 / 失败转兜底 / 全不可用报错。
 */
class MapServiceTest {

    private final CircuitBreakerRegistry circuitBreakerRegistry = CircuitBreakerRegistry.ofDefaults();
    private final ResilientCallExecutor resilientCallExecutor = new ResilientCallExecutor(
            circuitBreakerRegistry, BulkheadRegistry.ofDefaults());

    /** 可编程供应商。 */
    private static MapProvider provider(String name, boolean configured, boolean fail, String address) {
        return new MapProvider() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean isConfigured() {
                return configured;
            }

            @Override
            public RegeoResult regeo(double lat, double lng) throws MapProviderException {
                if (fail) {
                    throw new MapProviderException(name + " down");
                }
                return new RegeoResult(address, address);
            }

            @Override
            public List<PoiItem> searchAround(double lat, double lng, String keyword, int page, int pageSize) {
                return List.of();
            }

            @Override
            public List<PoiItem> searchByKeyword(String keyword, String city, int page, int pageSize) {
                return List.of();
            }

            @Override
            public byte[] staticMap(double lat, double lng, int zoom, int width, int height) {
                return fail ? null : new byte[]{1};
            }
        };
    }

    private MapRuntimeConfig config(String preferred) {
        MapRuntimeConfig.Props props = new MapRuntimeConfig.Props();
        props.setProvider(preferred);
        StringRedisTemplate redis = Mockito.mock(StringRedisTemplate.class, Mockito.RETURNS_DEEP_STUBS);
        return new MapRuntimeConfig(props, redis);
    }

    @Test
    void preferredProviderWins() {
        MapService service = service("amap", List.of(
                provider("amap", true, false, "高德地址"),
                provider("osm", true, false, "OSM地址")));
        assertThat(service.regeo(31, 121).formattedAddress()).isEqualTo("高德地址");
    }

    @Test
    void unconfiguredPreferredFallsBackToNext() {
        MapService service = service("amap", List.of(
                provider("amap", false, false, "高德地址"),   // 未配 key
                provider("osm", true, false, "OSM地址")));
        assertThat(service.regeo(31, 121).formattedAddress()).isEqualTo("OSM地址");
    }

    @Test
    void primaryFailureFallsBackToSecondary() {
        MapService service = service("amap", List.of(
                provider("amap", true, true, null),           // 配了但故障
                provider("osm", true, false, "OSM地址")));
        assertThat(service.regeo(31, 121).formattedAddress()).isEqualTo("OSM地址");
    }

    @Test
    void allUnavailableThrows() {
        MapService service = service("amap", List.of(
                provider("amap", false, false, null),
                provider("osm", false, false, null)));
        assertThatThrownBy(() -> service.regeo(31, 121)).isInstanceOf(LbsException.class);
    }

    /** 静态图仅走首选,不支持时返回 null(HTTP 404 → 客户端瓦片降级),不转兜底。 */
    @Test
    void staticMapReturnsNullWhenPrimaryLacksCapability() {
        MapService service = service("osm", List.of(
                provider("amap", true, false, "高德地址"),
                provider("osm", true, true, null)));
        assertThat(service.staticMap(31, 121, 15, 400, 240)).isNull();
    }

    @Test
    void openPrimaryCircuitFallsBackToSecondary() {
        circuitBreakerRegistry.circuitBreaker("map-amap").transitionToOpenState();
        MapService service = service("amap", List.of(
                provider("amap", true, false, "高德地址"),
                provider("osm", true, false, "OSM地址")));

        assertThat(service.regeo(31, 121).formattedAddress()).isEqualTo("OSM地址");
    }

    private MapService service(String preferred, List<MapProvider> providers) {
        return new MapService(config(preferred), resilientCallExecutor, providers);
    }
}
