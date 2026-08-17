package com.xy.lucky.ai.controller;

import com.xy.lucky.ai.domain.vo.ChatPromptVo;
import com.xy.lucky.ai.service.PromptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link PromptController} HTTP 契约测试。
 *
 * <p>无 {@code @Valid}；负向用空请求体（不可反序列化）触发 400。</p>
 */
class PromptControllerTest {

    private PromptService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PromptService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PromptController(service)).build();
    }

    @Test
    void list_返回Prompt列表() throws Exception {
        when(service.list()).thenReturn(List.of(new ChatPromptVo("1", "summary", "请总结：{topic}", "总结提示词")));

        mvc.perform(get("/api/v1/ai/prompts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("summary"));
    }

    @Test
    void add_新增Prompt_返回true() throws Exception {
        when(service.add(any())).thenReturn(true);

        mvc.perform(post("/api/v1/ai/prompts")
                        .contentType("application/json")
                        .content("{\"name\":\"summary\",\"prompt\":\"请总结：{topic}\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void add_空请求体_返回400() throws Exception {
        mvc.perform(post("/api/v1/ai/prompts").contentType("application/json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void update_更新Prompt_返回true() throws Exception {
        when(service.update(any())).thenReturn(true);

        mvc.perform(put("/api/v1/ai/prompts/1")
                        .contentType("application/json")
                        .content("{\"name\":\"summary\",\"prompt\":\"请总结：{topic}\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void delete_删除Prompt_返回true() throws Exception {
        when(service.delete("1")).thenReturn(true);

        mvc.perform(delete("/api/v1/ai/prompts/1"))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
        verify(service).delete("1");
    }
}
