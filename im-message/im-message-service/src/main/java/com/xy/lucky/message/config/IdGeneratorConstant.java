package com.xy.lucky.message.config;

/**
 * id 生成器常量
 */
public interface IdGeneratorConstant {

    /**
     * redis 号段   转换类型 long
     */
    String redis = "redis";

    /**
     * 雪花id    转换类型 long
     */
    String snowflake = "snowflake";

    /**
     * 雪花id增强版  转换类型 long
     */
    String uid = "uid";


    /**
     * uuid  转换类型 string
     */
    String uuid = "uuid";


    /**
     * 私聊消息id
     */
    String private_message_id = "private:message:id";

    /**
     * 群聊消息id
     */
    String group_message_id = "group:message:id";

    /**
     * 群操作消息 id
     */
    String group_action_id = "group:action:id";

    /**
     * 群邀请id
     */
    String group_invite_id = "group:invite:id";

    /**
     * 会话
     */
    String chat_id = "chat:id";

    /**
     * 消息操作消息 id
     */
    String message_action_id = "message:action:id";

    /**
     * 视频消息 id
     */
    String video_message_id = "video:message:id";

    /**
     * 会话 id
     */
    String session_id = "session:id";

    /**
     * 离线消息 id
     */
    String offline_message_id = "offline:message:id";

    /**
     * outbox 主键 id
     */
    String outbox_id = "outbox:id";

    /**
     * broker 关联 id
     */
    String correlation_id = "correlation:id";
}
