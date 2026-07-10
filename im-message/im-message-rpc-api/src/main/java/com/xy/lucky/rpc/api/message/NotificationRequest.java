package com.xy.lucky.rpc.api.message;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用通知下发请求（跨模块 RPC 契约）——统一通知模型。
 *
 * <p>一条逻辑通知可面向多个收件人；消息模块据此逐人投递：在线直推，离线且 {@link #persist} 为真时
 * 落离线库等重连补投。投递控制项（title/content/priority/silent/badge）随事件下发供客户端渲染。
 */
public record NotificationRequest(
        NotificationCategory category,
        /** 具体事件码，如 group.member.left / system.maintenance。 */
        String eventType,
        List<String> recipientIds,
        String requestId,
        String entityType,
        String entityId,
        String actorId,
        String targetId,
        /** 展示标题（系统/横幅类通知使用，可空）。 */
        String title,
        /** 展示正文（可空）。 */
        String content,
        /** 优先级：数值越大越优先，0 为普通。 */
        int priority,
        /** 静默：客户端不响铃/不计红点。 */
        boolean silent,
        /** 持久化：收件人离线时落库，重连后补投。 */
        boolean persist,
        /** 红点角标数（可空）。 */
        Integer badge,
        Map<String, Object> attributes
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static Builder of(NotificationCategory category, String eventType) {
        return new Builder(category, eventType);
    }

    /** 手写构建器（rpc-api 不引入 lombok）：避免十余个位置参数、可读且带默认值。 */
    public static final class Builder {
        private final NotificationCategory category;
        private final String eventType;
        private List<String> recipientIds = List.of();
        private String requestId;
        private String entityType;
        private String entityId;
        private String actorId;
        private String targetId;
        private String title;
        private String content;
        private int priority = 0;
        private boolean silent = false;
        private boolean persist = false;
        private Integer badge;
        private final Map<String, Object> attributes = new HashMap<>();

        private Builder(NotificationCategory category, String eventType) {
            this.category = category;
            this.eventType = eventType;
        }

        public Builder recipients(List<String> recipientIds) {
            this.recipientIds = recipientIds == null ? List.of() : List.copyOf(recipientIds);
            return this;
        }

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder entity(String entityType, String entityId) {
            this.entityType = entityType;
            this.entityId = entityId;
            return this;
        }

        public Builder actor(String actorId) {
            this.actorId = actorId;
            return this;
        }

        public Builder target(String targetId) {
            this.targetId = targetId;
            return this;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder content(String content) {
            this.content = content;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder silent(boolean silent) {
            this.silent = silent;
            return this;
        }

        public Builder persist(boolean persist) {
            this.persist = persist;
            return this;
        }

        public Builder badge(Integer badge) {
            this.badge = badge;
            return this;
        }

        public Builder attributes(Map<String, Object> extra) {
            if (extra != null) {
                extra.forEach((k, v) -> {
                    if (k != null && v != null) {
                        this.attributes.put(k, v);
                    }
                });
            }
            return this;
        }

        public NotificationRequest build() {
            return new NotificationRequest(category, eventType, recipientIds, requestId,
                    entityType, entityId, actorId, targetId, title, content,
                    priority, silent, persist, badge, Map.copyOf(attributes));
        }
    }
}
