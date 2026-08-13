package com.xy.lucky.ai.tools.weather;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.util.StringUtils;


@Slf4j
public class WeatherTool {

    private final WeatherHttpService weatherHttpService;

    public WeatherTool(WeatherHttpService weatherHttpService) {
        this.weatherHttpService = weatherHttpService;
    }


    @Tool(description = "使用 api.weather 获取天的预报和天气情况.")
    public String getWeatherServiceMethod(@ToolParam(description = "城市名称") String city,
                                          @ToolParam(description = "天气预报的天数。值的范围为1到14") int days) {

        if (!StringUtils.hasText(city)) {
            log.error("无效请求，必须传城市名称");
            return null;
        }
        String location = this.preprocessLocation(city);
        int safeDays = Math.max(1, Math.min(days, 14));
        String result = "获取天气数据失败";
        try {
            result = weatherHttpService.forecast(
                    location,
                    safeDays,
                    System.getenv().getOrDefault("WEATHER_API_KEY", ""));

            log.debug("获取天气数据成功: location={} days={}", location, safeDays);
        } catch (Exception e) {
            log.error("获取天气数据失败: {}", e.getMessage(), e);
        }
        return result;
    }

    /**
     * 处理中文地名
     *
     * @param location
     * @return
     */
    public String preprocessLocation(String location) {
        if (containsChinese(location)) {
//            return PinyinUtil.getPinyin(location, "");
        }
        return location;
    }

    /**
     * 判断是否包含中文
     *
     * @param str
     * @return
     */
    public boolean containsChinese(String str) {
        return str.matches(".*[\u4e00-\u9fa5].*");
    }
}
