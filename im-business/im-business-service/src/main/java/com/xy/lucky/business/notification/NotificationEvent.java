package com.xy.lucky.business.notification;

import java.util.HashMap;
import java.util.Map;

/**
 * 一条业务通知的领域描述（不含收件人）——用<b>可读的构建器</b>替代此前 8 个位置参数的调用，
 * 降低串位/漏参风险。收件人在发送时由 {@link NotificationCenter} 逐个填充。
 */
public record NotificationEvent(
        NotificationEventType type,
        String requestId,
        String entityType,
        String entityId,
        String actorId,
        String targetId,
        Map<String, Object> attributes
) {

    public static Builder of(NotificationEventType type) {
        return new Builder(type);
    }

    public static final class Builder {
        private final NotificationEventType type;
        private String requestId;
        private String entityType;
        private String entityId;
        private String actorId;
        private String targetId;
        private final Map<String, Object> attributes = new HashMap<>();

        private Builder(NotificationEventType type) {
            this.type = type;
        }

        public Builder requestId(Object requestId) {
            this.requestId = requestId == null ? null : String.valueOf(requestId);
            return this;
        }

        /** 通知涉及的实体类型/ID（如 group / friendship / friend_request）。 */
        public Builder entity(String entityType, Object entityId) {
            this.entityType = entityType;
            this.entityId = entityId == null ? null : String.valueOf(entityId);
            return this;
        }

        /** 触发者。 */
        public Builder actor(Object actorId) {
            this.actorId = actorId == null ? null : String.valueOf(actorId);
            return this;
        }

        /** 被作用对象。 */
        public Builder target(Object targetId) {
            this.targetId = targetId == null ? null : String.valueOf(targetId);
            return this;
        }

        public Builder attribute(String key, Object value) {
            if (key != null && value != null) {
                this.attributes.put(key, value);
            }
            return this;
        }

        public Builder attributes(Map<String, Object> extra) {
            if (extra != null) {
                // 过滤 null 键/值：JSON 属性中的 null 无意义，且下游 Map.copyOf 不接受 null 值
                extra.forEach((key, value) -> {
                    if (key != null && value != null) {
                        this.attributes.put(key, value);
                    }
                });
            }
            return this;
        }

        public NotificationEvent build() {
            return new NotificationEvent(type, requestId, entityType, entityId, actorId, targetId,
                    Map.copyOf(attributes));
        }
    }
}
