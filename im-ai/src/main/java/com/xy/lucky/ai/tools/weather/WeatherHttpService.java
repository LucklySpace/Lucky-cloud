package com.xy.lucky.ai.tools.weather;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

/**
 * WeatherAPI 声明式 HTTP 客户端。
 */
public interface WeatherHttpService {

    @GetExchange("/v1/forecast.json")
    String forecast(@RequestParam("q") String location,
                    @RequestParam("days") int days,
                    @RequestParam("key") String apiKey);
}
