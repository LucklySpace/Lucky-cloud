package com.xy.lucky.ai.controller;


import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.Map;

import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY;
import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_RETRIEVE_SIZE_KEY;

/**
 * MessageController 提供对单条消息的管理接口：
 * - 发送消息
 * - 获取最近 N 条消息
 * - 删除指定消息
 * - 重新生成 AI 回复
 */
@Slf4j
@RestController
@RequestMapping({"/api/chat", "/api/{version}/ai/chat"})
@Tag(name = "chat", description = "对话接口")
@CrossOrigin("*")
@RequiredArgsConstructor
public class ChatController {

    private final ChatClient chatClient;

    @Value("${lucky.im.ai.prompt.chat-template:请用简洁中文回答：{text}}")
    private String chatTemplate;

    @Resource
    @Qualifier("chatPostgresMemory")
    private ChatMemory chatPostgresMemory;


    /**
     * 简单单轮问答接口（无上下文）
     *
     * @param text 用户输入
     * @return AI 的响应文本
     */
    @GetMapping("/ask")
    @Operation(summary = "单轮问答")
    public String ask(@RequestParam("text") String text) {
        log.info("单轮问答请求: event=ai.chat action=ask status=received promptLen={}", text == null ? 0 : text.length());
        PromptTemplate template = new PromptTemplate(chatTemplate);
        Prompt prompt = template.create(Map.of("text", text));
        return chatClient.prompt(prompt).call().content().trim();
    }

    /**
     * 多轮对话接口
     *
     * @param sessionId 会话标识
     * @param text      用户输入
     * @return AI 响应文本
     */
    @PostMapping(value = "/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "多轮对话SSE流")
    public Flux<ServerSentEvent<String>> chat(@RequestParam("sessionId") String sessionId, @RequestParam(value = "text", defaultValue = "Hello!") String text) {
        log.debug("多轮对话流式请求: event=ai.chat action=stream status=received sessionId={} promptLen={}", sessionId, text == null ? 0 : text.length());
        PromptTemplate template = new PromptTemplate(chatTemplate);
        Prompt prompt = template.create(Map.of("text", text));
        return chatClient.prompt(prompt)
                .advisors(advisorSpec -> advisorSpec.param(CHAT_MEMORY_CONVERSATION_ID_KEY, sessionId).param(CHAT_MEMORY_RETRIEVE_SIZE_KEY, 100))
                .stream().content()
                .map(content -> ServerSentEvent.builder(content).event("message").build())
                .concatWithValues(
                        ServerSentEvent.builder("[DONE]")
                                .event("end")
                                .build()
                )
                .onErrorResume(e -> {
                    log.error("多轮对话流式异常: event=ai.chat action=stream status=failed sessionId={}", sessionId, e);
                    return Flux.just(ServerSentEvent.builder("Error: " + e.getMessage())
                            .event("error")
                            .build());
                });
    }
}

