package com.xy.lucky.lbs.controller;

import com.xy.lucky.lbs.map.MapProvider;
import com.xy.lucky.lbs.map.MapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-lbs 地图数据入口 {@link MapController}（servlet / MockMvc 范式）。
 * 服务层 mock，聚焦路由、必填参数与响应序列化契约；缺失参数走 Spring 默认 400。
 */
class MapControllerTest {

    private MapService mapService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mapService = mock(MapService.class);
        mvc = MockMvcBuilders.standaloneSetup(new MapController(mapService)).build();
    }

    @Test
    void regeoShouldReturnFormattedAddress() throws Exception {
        when(mapService.regeo(anyDouble(), anyDouble()))
                .thenReturn(new MapProvider.RegeoResult("北京市朝阳区", "朝阳区"));

        mvc.perform(get("/api/v1/lbs/map/regeo")
                        .param("lat", "39.9")
                        .param("lng", "116.4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formattedAddress").value("北京市朝阳区"))
                .andExpect(jsonPath("$.shortName").value("朝阳区"));
    }

    @Test
    void regeoShouldRejectMissingLat() throws Exception {
        mvc.perform(get("/api/v1/lbs/map/regeo").param("lng", "116.4"))
                .andExpect(status().isBadRequest());
    }
}
