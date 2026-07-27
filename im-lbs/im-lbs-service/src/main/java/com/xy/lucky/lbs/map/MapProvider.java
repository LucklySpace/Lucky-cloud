package com.xy.lucky.lbs.map;

import java.util.List;

/**
 * 地图供应商 SPI:一个实现 = 一家地图数据服务(逆地理 / POI / 静态图)。
 *
 * <p>与短信多渠道同范式:{@link #isConfigured()} 为 false 的供应商不参与选择;
 * key 只存在于服务端(yml env 兜底 + im-system 后台 im_config {@code lbs.map} 覆盖),
 * 静态图经本服务<b>代理</b>下发字节,客户端永远接触不到 key。
 *
 * <p>能力允许部分缺失:OSM 无官方静态图(返回 null),客户端降级为瓦片渲染;
 * 供应商选择与降级见 {@code MapService}。
 */
public interface MapProvider {

    /** 供应商名(小写):amap / osm。 */
    String name();

    /** 凭证/端点是否可用。 */
    boolean isConfigured();

    /**
     * 逆地理编码:坐标 → 结构化地址。
     *
     * @return 无法解析时返回 null(调用方决定兜底文案)
     */
    RegeoResult regeo(double lat, double lng) throws MapProviderException;

    /**
     * 周边 POI(选点页「附近地点」列表)。
     *
     * @param keyword 可空;非空时在周边内按关键词过滤
     */
    List<PoiItem> searchAround(double lat, double lng, String keyword, int page, int pageSize)
            throws MapProviderException;

    /** 关键词搜索(选点页搜索框;city 可空)。 */
    List<PoiItem> searchByKeyword(String keyword, String city, int page, int pageSize)
            throws MapProviderException;

    /**
     * 静态地图图片(消息气泡缩略图)。
     *
     * @return PNG/JPEG 字节;供应商不支持时返回 null(HTTP 侧 404,客户端瓦片降级)
     */
    byte[] staticMap(double lat, double lng, int zoom, int width, int height) throws MapProviderException;

    /** 逆地理结果:格式化地址 + 语义化短名(POI/道路,作位置标题兜底)。 */
    record RegeoResult(String formattedAddress, String shortName) {
    }

    /** POI 条目(坐标 WGS84/GCJ02 由供应商决定,契约上按「与地图渲染同源」处理)。 */
    record PoiItem(String id, String name, String address, double lat, double lng, Integer distanceMeters) {
    }

    /** 供应商调用失败(网络/服务商拒绝);消息面向日志,不含 key。 */
    class MapProviderException extends Exception {
        public MapProviderException(String message) {
            super(message);
        }

        public MapProviderException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
