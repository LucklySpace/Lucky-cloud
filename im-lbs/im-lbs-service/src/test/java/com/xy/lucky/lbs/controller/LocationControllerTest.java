package com.xy.lucky.lbs.controller;

import com.xy.lucky.lbs.domain.vo.LocationVo;
import com.xy.lucky.lbs.service.LocationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-lbs 位置上报/附近的人入口 {@link LocationController}（servlet / MockMvc 范式）。
 *
 * <p>身份取 {@link org.slf4j.MDC} 中网关注入的 {@code userId}（经 TraceIdFilter 写入）；服务层 mock。
 * 校验失败走 Spring 默认 400。
 */
class LocationControllerTest {

    private LocationService locationService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        locationService = mock(LocationService.class);
        mvc = MockMvcBuilders.standaloneSetup(new LocationController(locationService)).build();
        MDC.put("userId", "1001");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void searchNearbyShouldReturnNearbyUsers() throws Exception {
        when(locationService.searchNearby(eq("1001"), any()))
                .thenReturn(List.of(LocationVo.builder().userId("2001").distance(100.0).build()));

        mvc.perform(post("/api/v1/lbs/nearby")
                        .contentType("application/json")
                        .content("{\"radius\":5000,\"limit\":20,\"page\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("2001"));
    }

    @Test
    void reportLocationShouldAcceptAndReturn200() throws Exception {
        mvc.perform(post("/api/v1/lbs/location")
                        .contentType("application/json")
                        .content("{\"longitude\":116.39,\"latitude\":39.9}"))
                .andExpect(status().isOk());
    }

    @Test
    void searchNearbyShouldRejectMissingBody() throws Exception {
        mvc.perform(post("/api/v1/lbs/nearby")
                        .contentType("application/json"))
                .andExpect(status().isBadRequest());
    }
}
