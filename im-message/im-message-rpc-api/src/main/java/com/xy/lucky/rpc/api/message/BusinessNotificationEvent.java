package com.xy.lucky.rpc.api.message;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * Business domain realtime notification payload.
 */
public record BusinessNotificationEvent(
        String eventId,
        Integer version,
        String eventType,
        String requestId,
        String entityType,
        String entityId,
        String actorId,
        String recipientId,
        String targetId,
        Long occurredAt,
        Map<String, Object> attributes
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
