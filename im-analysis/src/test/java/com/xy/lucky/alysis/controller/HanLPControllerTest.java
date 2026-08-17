package com.xy.lucky.alysis.controller;

import com.xy.lucky.alysis.service.HanLPService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-analysis 语义分析接口 {@link HanLPController}（servlet）。
 * 验证路由 + 参数绑定 + 缺失必填参数的负向（400）。
 */
class HanLPControllerTest {

    private HanLPService hanLPService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        hanLPService = mock(HanLPService.class);
        HanLPController controller = new HanLPController();
        ReflectionTestUtils.setField(controller, "hanLPService", hanLPService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void convertAndPinyinFirstLetterShouldReturnList() throws Exception {
        when(hanLPService.convertAndPinyinFirstLetter(anyString())).thenReturn(List.of("a", "b"));

        mvc.perform(post("/api/v1/analysis/convertAndPinyinFirstLetter").param("content", "你好"))
                .andExpect(status().isOk())
                .andExpect(content().json("[\"a\",\"b\"]"));

        verify(hanLPService).convertAndPinyinFirstLetter("你好");
    }

    @Test
    void similarityShouldReturnDouble() throws Exception {
        when(hanLPService.similarity("你好", "您好")).thenReturn(0.86);

        mvc.perform(post("/api/v1/analysis/similarity")
                        .param("content1", "你好")
                        .param("content2", "您好"))
                .andExpect(status().isOk())
                .andExpect(content().string("0.86"));
    }

    @Test
    void extractKeywordShouldRejectMissingContent() throws Exception {
        mvc.perform(post("/api/v1/analysis/extractKeyword").param("size", "3"))
                .andExpect(status().isBadRequest());
    }
}
