package com.xy.lucky.lbs.map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.ResponseEntity;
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
 * 高德地图供应商(Web 服务 API)。国内主力:逆地理 v3/geocode/regeo、周边 v5/place/around、
 * 关键词 v5/place/text、静态图 v3/staticmap(代理下发,key 不出服务端)。
 *
 * <p>坐标系:高德全线 GCJ-02;客户端瓦片(OSM,WGS-84)与高德静态图并存时的少量偏移
 * 属已知折衷,选点与展示均以「同源渲染」为准(气泡缩略图用高德静态图 = 与 POI 同源)。
 * 响应 status!=1 视为服务商拒绝(infocode 进日志,便于配额/key 排障)。
 */
@Component
public class AmapMapProvider implements MapProvider {

    private final MapRuntimeConfig config;
    private final ObjectMapper mapper;
    private final RestClient restClient;

    public AmapMapProvider(MapRuntimeConfig config,
                           ObjectMapper mapper,
                           RestClient.Builder restClientBuilder) {
        this.config = config;
        this.mapper = mapper;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(Duration.ofSeconds(3))
                .withReadTimeout(Duration.ofSeconds(5));
        this.restClient = restClientBuilder.clone()
                .baseUrl(config.amap().getEndpoint())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public String name() {
        return "amap";
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(config.amap().getKey());
    }

    @Override
    public RegeoResult regeo(double lat, double lng) throws MapProviderException {
        JsonNode root = getJson("/v3/geocode/regeo?location=" + lng + "," + lat
                + "&extensions=base&key=" + config.amap().getKey());
        JsonNode regeocode = root.path("regeocode");
        String formatted = regeocode.path("formatted_address").asText(null);
        if (!StringUtils.hasText(formatted)) {
            return null;
        }
        JsonNode comp = regeocode.path("addressComponent");
        String shortName = firstText(comp.path("streetNumber").path("street"), comp.path("township"),
                comp.path("district"));
        return new RegeoResult(formatted, StringUtils.hasText(shortName) ? shortName : formatted);
    }

    @Override
    public List<PoiItem> searchAround(double lat, double lng, String keyword, int page, int pageSize)
            throws MapProviderException {
        String url = "/v5/place/around?location=" + lng + "," + lat
                + "&radius=1000&sortrule=distance"
                + "&page_size=" + pageSize + "&page_num=" + Math.max(1, page)
                + (StringUtils.hasText(keyword) ? "&keywords=" + encode(keyword) : "")
                + "&key=" + config.amap().getKey();
        return parsePois(getJson(url));
    }

    @Override
    public List<PoiItem> searchByKeyword(String keyword, String city, int page, int pageSize)
            throws MapProviderException {
        String url = "/v5/place/text?keywords=" + encode(keyword)
                + (StringUtils.hasText(city) ? "&region=" + encode(city) : "")
                + "&page_size=" + pageSize + "&page_num=" + Math.max(1, page)
                + "&key=" + config.amap().getKey();
        return parsePois(getJson(url));
    }

    @Override
    public byte[] staticMap(double lat, double lng, int zoom, int width, int height) throws MapProviderException {
        String url = "/v3/staticmap?location=" + lng + "," + lat
                + "&zoom=" + zoom + "&size=" + width + "*" + height
                + "&markers=mid,,A:" + lng + "," + lat
                + "&key=" + config.amap().getKey();
        try {
            ResponseEntity<byte[]> response = restClient.get().uri(url).retrieve().toEntity(byte[].class);
            byte[] bytes = response.getBody();
            if (bytes == null) {
                throw new MapProviderException("amap staticmap 响应为空");
            }
            // 高德出错时返回 JSON(带 status/info),不能把错误 JSON 当图片下发
            if (response.getHeaders().getContentType() != null
                    && response.getHeaders().getContentType().isCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON)) {
                throw new MapProviderException("amap staticmap 拒绝: " + new String(bytes, StandardCharsets.UTF_8));
            }
            return bytes;
        } catch (RestClientResponseException e) {
            throw new MapProviderException("amap staticmap HTTP " + e.getStatusCode().value(), e);
        } catch (MapProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new MapProviderException("amap staticmap 请求失败", e);
        }
    }

    private List<PoiItem> parsePois(JsonNode root) {
        List<PoiItem> result = new ArrayList<>();
        for (JsonNode poi : root.path("pois")) {
            double[] loc = parseLocation(poi.path("location").asText(""));
            if (loc == null) {
                continue;
            }
            String distance = poi.path("distance").asText("");
            result.add(new PoiItem(
                    poi.path("id").asText(null),
                    poi.path("name").asText(""),
                    poi.path("address").asText(""),
                    loc[1], loc[0],
                    distance.matches("\\d+") ? Integer.parseInt(distance) : null));
        }
        return result;
    }

    /** 高德 location 格式 "lng,lat"。 */
    private static double[] parseLocation(String location) {
        String[] parts = location.split(",");
        if (parts.length != 2) {
            return null;
        }
        try {
            return new double[]{Double.parseDouble(parts[0]), Double.parseDouble(parts[1])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private JsonNode getJson(String pathAndQuery) throws MapProviderException {
        try {
            String body = restClient.get().uri(pathAndQuery).retrieve().body(String.class);
            if (body == null) {
                throw new MapProviderException("amap 响应为空");
            }
            JsonNode root = mapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                throw new MapProviderException("amap 拒绝: " + root.path("infocode").asText()
                        + " " + root.path("info").asText());
            }
            return root;
        } catch (RestClientResponseException e) {
            throw new MapProviderException("amap HTTP " + e.getStatusCode().value(), e);
        } catch (MapProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new MapProviderException("amap 请求失败: " + e.getMessage(), e);
        }
    }

    private static String firstText(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            String text = node.isTextual() ? node.asText() : null;
            if (StringUtils.hasText(text)) {
                return text;
            }
        }
        return null;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
