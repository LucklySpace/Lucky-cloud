package com.xy.lucky.lbs.controller;

import com.xy.lucky.lbs.domain.vo.RegionVo;
import com.xy.lucky.lbs.service.RegionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-lbs 行政区划查询入口 {@link RegionController}（servlet / MockMvc 范式）。
 * 服务层 mock，聚焦路由、必填参数与响应序列化契约；缺失参数走 Spring 默认 400。
 */
class RegionControllerTest {

    private RegionService regionService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        regionService = mock(RegionService.class);
        mvc = MockMvcBuilders.standaloneSetup(new RegionController(regionService)).build();
    }

    @Test
    void getProvincesShouldReturnProvinceList() throws Exception {
        when(regionService.getProvinces()).thenReturn(List.of(
                RegionVo.builder().code(110000L).name("北京市").level(1).build()));

        mvc.perform(get("/api/v1/lbs/region/provinces"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value(110000))
                .andExpect(jsonPath("$[0].name").value("北京市"));
    }

    @Test
    void getCitiesShouldRejectMissingCode() throws Exception {
        mvc.perform(get("/api/v1/lbs/region/cities"))
                .andExpect(status().isBadRequest());
    }
}
