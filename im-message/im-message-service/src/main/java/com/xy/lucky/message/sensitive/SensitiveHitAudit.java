package com.xy.lucky.message.sensitive;

import java.util.List;

/**
 * 敏感词命中审计留痕：谁（{@code userId}）在什么会话（{@code scene}/{@code target}）发的哪段文本
 * （{@code snippet} 截断原文）命中了哪些词（{@code words}），被如何处置（{@code action}=block/mask）。
 * 聚合计数（{@code im:sensitive:hits}）回答「哪些词最常被触发」，本留痕回答「具体某条命中的来龙去脉」，供合规/取证。
 */
public record SensitiveHitAudit(String userId,
                                String scene,
                                String target,
                                String action,
                                List<String> words,
                                String snippet,
                                long timestamp) {
}
