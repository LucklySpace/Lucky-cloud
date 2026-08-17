package com.xy.lucky.ai.controller;

import com.xy.lucky.ai.domain.vo.ChatSessionVo;
import com.xy.lucky.ai.service.ChatSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link SessionController} HTTP 契约测试。
 *
 * <p>无 {@code @Valid} 请求体；负向用缺 {@code userId} 必填参数触发 400。</p>
 */
class SessionControllerTest {

    private ChatSessionService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ChatSessionService.class);
        mvc = MockMvcBuilders.standaloneSetup(new SessionController(service)).build();
    }

    @Test
    void list_返回用户会话列表() throws Exception {
        when(service.listByUser("u1")).thenReturn(List.of(new ChatSessionVo().setId("s1").setTitle("t1")));

        mvc.perform(get("/api/v1/ai/session/list").param("userId", "u1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("s1"));
    }

    @Test
    void list_缺userId_返回400() throws Exception {
        mvc.perform(get("/api/v1/ai/session/list"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getSession_返回会话详情() throws Exception {
        when(service.getWithMessages("s1")).thenReturn(new ChatSessionVo().setId("s1").setTitle("t1"));

        mvc.perform(get("/api/v1/ai/session/s1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("s1"));
    }

    @Test
    void create_创建会话返回新会话() throws Exception {
        when(service.create("u1")).thenReturn(new ChatSessionVo().setId("s-new"));

        mvc.perform(get("/api/v1/ai/session/create").param("userId", "u1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("s-new"));
    }

    @Test
    void delete_删除会话() throws Exception {
        mvc.perform(delete("/api/v1/ai/session/delete").param("sessionId", "s1"))
                .andExpect(status().isOk());
        verify(service).delete(anyString());
    }
}
