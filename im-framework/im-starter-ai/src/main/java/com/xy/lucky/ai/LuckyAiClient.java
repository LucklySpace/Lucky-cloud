package com.xy.lucky.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

/** Provider-neutral facade built from Spring AI's managed ChatClient.Builder. */
public final class LuckyAiClient {

    private final ChatClient chatClient;

    public LuckyAiClient(ChatClient.Builder builder, AiProperties properties) {
        ChatClient.Builder configured = StringUtils.hasText(properties.getSystemPrompt())
                ? builder.defaultSystem(properties.getSystemPrompt()) : builder;
        this.chatClient = configured.build();
    }

    public String chat(String userMessage) {
        return chatClient.prompt().user(userMessage).call().content();
    }

    public Flux<String> stream(String userMessage) {
        return chatClient.prompt().user(userMessage).stream().content();
    }

    public <T> T entity(String userMessage, Class<T> responseType) {
        return chatClient.prompt().user(userMessage).call().entity(responseType);
    }

    public ChatClient nativeClient() {
        return chatClient;
    }
}
