package com.xy.lucky.lbs.map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * OSM / Nominatim 兜底供应商:免 key 可跑通全链路,海外可用;国内 POI 质量弱于高德,
 * 仅在高德未配置 key 或显式选择时启用。
 *
 * <p>约束(Nominatim 公共实例使用政策):必须携带可识别 User-Agent;禁止高频调用——
 * 上游已有网关限流,此处不再额外排队。周边搜索用 bounded viewbox(约 ±0.01° ≈ 1km)模拟;
 * <b>无静态图能力</b>(返回 null → HTTP 404),客户端降级为瓦片渲染。坐标系 WGS-84。
 */
@Component
public class OsmMapProvider implements MapProvider {

    private final MapRuntimeConfig config;
    private final ObjectMapper mapper;
    private final RestClient restClient;

    public OsmMapProvider(MapRuntimeConfig config,
                          ObjectMapper mapper,
                          RestClient.Builder restClientBuilder) {
        this.config = config;
        this.mapper = mapper;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(Duration.ofSeconds(3))
                .withReadTimeout(Duration.ofSeconds(6));
        this.restClient = restClientBuilder.clone()
                .baseUrl(config.osm().getEndpoint())
                .defaultHeader("User-Agent", config.osm().getUserAgent())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public String name() {
        return "osm";
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(config.osm().getEndpoint());
    }

    @Override
    public RegeoResult regeo(double lat, double lng) throws MapProviderException {
        JsonNode root = getJson("/reverse?format=jsonv2&lat=" + lat + "&lon=" + lng
                + "&accept-language=zh-CN,zh");
        String display = root.path("display_name").asText(null);
        if (!StringUtils.hasText(display)) {
            return null;
        }
        String shortName = root.path("name").asText(null);
        return new RegeoResult(display, StringUtils.hasText(shortName) ? shortName : display);
    }

    @Override
    public List<PoiItem> searchAround(double lat, double lng, String keyword, int page, int pageSize)
            throws MapProviderException {
        // Nominatim 无「周边」语义:bounded viewbox 限制在 ~1km 框内搜索;无关键词时搜通用 amenity
        double d = 0.01;
        String q = StringUtils.hasText(keyword) ? keyword : "amenity";
        String url = "/search?format=jsonv2&q=" + encode(q)
                + "&viewbox=" + (lng - d) + "," + (lat + d) + "," + (lng + d) + "," + (lat - d)
                + "&bounded=1&limit=" + pageSize + "&accept-language=zh-CN,zh";
        return parse(getJsonArray(url), lat, lng);
    }

    @Override
    public List<PoiItem> searchByKeyword(String keyword, String city, int page, int pageSize)
            throws MapProviderException {
        String q = StringUtils.hasText(city) ? city + " " + keyword : keyword;
        return parse(getJsonArray("/search?format=jsonv2&q=" + encode(q)
                + "&limit=" + pageSize + "&accept-language=zh-CN,zh"), null, null);
    }

    @Override
    public byte[] staticMap(double lat, double lng, int zoom, int width, int height) {
        return null; // OSM 无官方静态图服务 → 客户端瓦片降级
    }

    private List<PoiItem> parse(JsonNode array, Double fromLat, Double fromLng) {
        List<PoiItem> result = new ArrayList<>();
        for (JsonNode item : array) {
            double lat = item.path("lat").asDouble(Double.NaN);
            double lng = item.path("lon").asDouble(Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lng)) {
                continue;
            }
            Integer distance = null;
            if (fromLat != null && fromLng != null) {
                distance = (int) haversineMeters(fromLat, fromLng, lat, lng);
            }
            String name = item.path("name").asText("");
            String display = item.path("display_name").asText("");
            result.add(new PoiItem(item.path("place_id").asText(null),
                    StringUtils.hasText(name) ? name : display, display, lat, lng, distance));
        }
        return result;
    }

    static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    private JsonNode getJson(String pathAndQuery) throws MapProviderException {
        return fetch(pathAndQuery);
    }

    private JsonNode getJsonArray(String pathAndQuery) throws MapProviderException {
        return fetch(pathAndQuery);
    }

    private JsonNode fetch(String pathAndQuery) throws MapProviderException {
        try {
            String body = restClient.get().uri(pathAndQuery).retrieve().body(String.class);
            if (body == null) {
                throw new MapProviderException("osm 响应为空");
            }
            return mapper.readTree(body);
        } catch (RestClientResponseException e) {
            throw new MapProviderException("osm HTTP " + e.getStatusCode().value(), e);
        } catch (MapProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new MapProviderException("osm 请求失败: " + e.getMessage(), e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
