package com.xy.lucky.leaf.service;

/**
 * 业务 ID 在 leaf 中的号段 key，仅服务内部使用。
 */
final class BizIdKeys {

    static final String PRIVATE_MESSAGE = "private:message:id";
    static final String GROUP_MESSAGE = "group:message:id";
    static final String GROUP_ACTION = "group:action:id";
    static final String MESSAGE_ACTION = "message:action:id";
    static final String VIDEO_MESSAGE = "video:message:id";
    static final String GROUP_INVITE = "group:invite:id";
    static final String CHAT = "chat:id";
    static final String GROUP = "group:id";
    static final String SESSION = "session:id";
    static final String GROUP_MEMBER = "group:member:id";
    static final String GROUP_MEMBER_SORT = "group:member:sort:id";
    static final String GROUP_NOTICE = "group:notice:id";
    static final String FRIEND_APPLY = "friend:apply:id";
    static final String FRIENDSHIP_REQUEST = "friend:request:id";
    static final String FRIENDSHIP = "friendship:id";
    static final String OFFLINE_MESSAGE = "offline:message:id";
    static final String OUTBOX = "outbox:id";
    static final String CORRELATION = "correlation:id";
    static final String AUTH_TOKEN = "token:id";
    static final String OSS_UPLOAD = "oss:upload:id";
    static final String OSS_OBJECT = "oss:object:id";

    private BizIdKeys() {
    }
}
