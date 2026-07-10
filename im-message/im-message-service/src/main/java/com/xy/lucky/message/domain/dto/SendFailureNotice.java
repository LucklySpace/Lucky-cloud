package com.xy.lucky.message.domain.dto;

import java.io.Serial;
import java.io.Serializable;

/**
 * Structured realtime notice returned to the original sender when upstream processing fails.
 */
public record SendFailureNotice(
        String requestId,
        Integer originalCode,
        String reason,
        Long timestamp
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
