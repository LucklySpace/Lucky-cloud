package com.xy.lucky.ai.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ChatController} HTTP 契约测试。
 *
 * <p>{@code ChatClient} 为具体类，mock 其 {@code prompt -> call -> content} / {@code prompt -> advisors -> stream -> content}
 * 链；{@code chatTemplate} 为 {@code @Value} 注入字段，用 {@link ReflectionTestUtils} 赋值。</p>
 */
class ChatControllerTest {

    private ChatClient chatClient;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        ChatController controller = new ChatController(chatClient);
        ReflectionTestUtils.setField(controller, "chatTemplate", "请用简洁中文回答：{text}");
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void ask_单轮问答返回AI文本() throws Exception {
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt(any(Prompt.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("hello reply");

        mvc.perform(get("/api/v1/ai/chat/ask").param("text", "hi"))
                .andExpect(status().isOk())
                .andExpect(content().string("hello reply"));
    }

    @Test
    void ask_缺text_返回400() throws Exception {
        mvc.perform(get("/api/v1/ai/chat/ask"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void stream_多轮对话返回SSE流() throws Exception {
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.StreamResponseSpec streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);
        when(chatClient.prompt(any(Prompt.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.any(java.util.function.Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("hello", "world"));

        var result = mvc.perform(post("/api/v1/ai/chat/ask/stream")
                        .param("sessionId", "s1")
                        .param("text", "hi"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/event-stream"));
    }
}
