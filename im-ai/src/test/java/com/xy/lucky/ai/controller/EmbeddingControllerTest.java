package com.xy.lucky.ai.controller;

import com.xy.lucky.ai.service.EmbeddingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link EmbeddingController} HTTP 契约测试。
 */
class EmbeddingControllerTest {

    private EmbeddingService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(EmbeddingService.class);
        mvc = MockMvcBuilders.standaloneSetup(new EmbeddingController(service)).build();
    }

    @Test
    void add_上传文件入库() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "doc.txt", "text/plain", "hello".getBytes());

        mvc.perform(multipart("/api/v1/ai/embedding/add").file(file))
                .andExpect(status().isOk());
        verify(service).add(any());
    }

    @Test
    void search_语义搜索返回结果() throws Exception {
        when(service.search("hi")).thenReturn(List.of("doc1", "doc2"));

        mvc.perform(get("/api/v1/ai/embedding/search").param("text", "hi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("doc1"));
    }

    @Test
    void search_缺text_返回400() throws Exception {
        mvc.perform(get("/api/v1/ai/embedding/search"))
                .andExpect(status().isBadRequest());
    }
}
