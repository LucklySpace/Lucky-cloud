package com.xy.lucky.lbs.controller;

import com.xy.lucky.lbs.map.MapProvider;
import com.xy.lucky.lbs.map.MapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * 地图数据接口(位置消息选点/展示的数据源;网关路由 /lbs/**)。
 *
 * <p>供应商 key 只在服务端(yml/im_config),静态图经本服务代理下发字节——客户端永不接触 key。
 * 静态图带 CDN 友好的 Cache-Control:同一坐标缩略图在会话双方与历史回看中高频复用。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/lbs/map", "/api/{version}/lbs/map"})
@Tag(name = "map", description = "地图数据接口(逆地理/POI/静态图)")
public class MapController {

    private final MapService mapService;

    @GetMapping("/regeo")
    @Operation(summary = "逆地理编码", description = "坐标 → 结构化地址(选点页初始地址)")
    public MapProvider.RegeoResult regeo(@RequestParam double lat, @RequestParam double lng) {
        // 热路径:随地图平移高频触发,入口用 DEBUG;坐标敏感不落明文
        log.debug("逆地理编码: event=lbs.map action=regeo status=received");
        return mapService.regeo(lat, lng);
    }

    @GetMapping("/poi/around")
    @Operation(summary = "周边 POI", description = "选点页「附近地点」列表,按距离排序")
    public List<MapProvider.PoiItem> around(@RequestParam double lat, @RequestParam double lng,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int pageSize) {
        // 热路径:选点页周边刷新,入口用 DEBUG;坐标敏感不落明文,仅记分页与关键词长度
        log.debug("周边 POI: event=lbs.map action=poi-around status=received keywordLen={} page={} pageSize={}",
                keyword == null ? 0 : keyword.length(), page, pageSize);
        return mapService.searchAround(lat, lng, keyword, page, pageSize);
    }

    @GetMapping("/poi/search")
    @Operation(summary = "关键词搜索 POI", description = "选点页搜索框")
    public List<MapProvider.PoiItem> search(@RequestParam String keyword,
                                            @RequestParam(required = false) String city,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int pageSize) {
        // 只记城市/分页与关键词长度,不落用户输入的搜索词明文
        log.info("关键词搜索 POI: event=lbs.map action=poi-search status=received keywordLen={} city={} page={} pageSize={}",
                keyword == null ? 0 : keyword.length(), city, page, pageSize);
        return mapService.searchByKeyword(keyword, city, page, pageSize);
    }

    @GetMapping("/staticmap")
    @Operation(summary = "静态地图缩略图", description = "位置消息气泡缩略图;供应商不支持时 404,客户端瓦片降级")
    public ResponseEntity<byte[]> staticMap(@RequestParam double lat, @RequestParam double lng,
                                            @RequestParam(defaultValue = "15") int zoom,
                                            @RequestParam(defaultValue = "400") int width,
                                            @RequestParam(defaultValue = "240") int height) {
        // 热路径:消息气泡缩略图高频请求,入口用 DEBUG;坐标敏感不落明文,仅记渲染参数
        log.debug("静态地图缩略图: event=lbs.map action=static-map status=received zoom={} width={} height={}", zoom, width, height);
        byte[] image = mapService.staticMap(lat, lng, zoom, width, height);
        if (image == null || image.length == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(image);
    }
}
