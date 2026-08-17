package com.xy.lucky.translation.controller;

import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.service.TranslationFacadeService;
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
 * {@link TranslationProviderController} HTTP 契约测试。
 */
class TranslationProviderControllerTest {

    private TranslationFacadeService facade;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        facade = mock(TranslationFacadeService.class);
        mvc = MockMvcBuilders.standaloneSetup(new TranslationProviderController(facade)).build();
    }

    @Test
    void providers_返回供应商元信息列表() throws Exception {
        when(facade.providers()).thenReturn(List.of(
                new TranslationProviderInfo(TranslationProviderType.OPENAI_COMPATIBLE, true, "gpt-4o-mini", "https://api.example.com/v1")
        ));

        mvc.perform(get("/api/v1/translation-providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].provider").value("OPENAI_COMPATIBLE"))
                .andExpect(jsonPath("$[0].enabled").value(true))
                .andExpect(jsonPath("$[0].modelName").value("gpt-4o-mini"));
    }

    @Test
    void providers_无供应商_返回空列表() throws Exception {
        when(facade.providers()).thenReturn(List.of());

        mvc.perform(get("/api/v1/translation-providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}
