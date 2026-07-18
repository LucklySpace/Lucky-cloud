package com.xy.lucky.system.function.relationship.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FriendRequestHandleRequest(
        @NotNull @Positive Long id,
        @NotNull Short status,
        Long operatorId,
        String remark
) {
}
