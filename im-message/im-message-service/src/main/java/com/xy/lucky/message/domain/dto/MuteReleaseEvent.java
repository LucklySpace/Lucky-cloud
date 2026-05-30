package com.xy.lucky.message.domain.dto;

import lombok.Data;

/**
 * 禁言到期事件（通过延迟死信队列触发）
 */
@Data
public class MuteReleaseEvent {

    public static final String SCOPE_GROUP_USER = "GROUP_USER";
    public static final String SCOPE_GROUP_ALL = "GROUP_ALL";

    private String scope;
    private String groupId;
    private String userId;
    private Long expectedExpireAt;
}
