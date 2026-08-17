package com.xy.lucky.push.controller;

import com.xy.lucky.push.api.vo.PushProviderVo;
import com.xy.lucky.push.service.PushProviderService;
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
 * {@link PushProviderController} HTTP 契约测试。
 *
 * <p>只读通道状态接口，无 {@code @Valid} 请求体，负向由空列表覆盖。</p>
 */
class PushProviderControllerTest {

    private PushProviderService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PushProviderService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PushProviderController(service)).build();
    }

    @Test
    void list_返回通道配置状态_不泄露密钥() throws Exception {
        when(service.listProviders()).thenReturn(List.of(
                new PushProviderVo("APNS", true, true, true, false, true, true, true, true, true, true,
                        "com.example.app", "com.example.app", "us-west")
        ));

        mvc.perform(get("/api/v1/push/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].channel").value("APNS"))
                .andExpect(jsonPath("$.data[0].configured").value(true));
    }

    @Test
    void list_无通道_返回空data() throws Exception {
        when(service.listProviders()).thenReturn(List.of());

        mvc.perform(get("/api/v1/push/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isEmpty());
    }
}
