package com.xy.lucky.business.config;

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
     * 群邀请id
     */
    String group_invite_id = "group:invite:id";

    /**
     * 会话
     */
    String chat_id = "chat:id";

    /**
     * 群组 id
     */
    String group_id = "group:id";

    /**
     * 会话 id
     */
    String session_id = "session:id";

    /**
     * 群成员记录 id
     */
    String group_member_id = "group:member:id";

    /**
     * 群成员排序 id
     */
    String group_member_sort_id = "group:member:sort:id";

    /**
     * 群公告 id
     */
    String group_notice_id = "group:notice:id";

    /**
     * 好友申请单 id
     */
    String friend_apply_id = "friend:apply:id";

    /**
     * 好友申请记录 id
     */
    String friendship_request_id = "friend:request:id";

    /**
     * 好友关系 id
     */
    String friendship_id = "friendship:id";
}
