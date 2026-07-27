package com.xy.lucky.core.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;


@Getter
@AllArgsConstructor
@NoArgsConstructor
public enum IMessageContentType {

    /**
     * 系统 / 提示
     */
    TIP(0, "系统提示"),

    /**
     * 文本类（1-99）
     */
    TEXT(1, "纯文本"),
    MARKDOWN(2, "Markdown 文本"),
    RICH_TEXT(3, "富文本（带样式/HTML）"),

    /**
     * 媒体（100-199）
     */
    IMAGE(100, "图片"),
    GIF(101, "动画图片(GIF/WebP)"),
    VIDEO(110, "视频"),
    AUDIO(120, "语音/音频"),
    STICKER(130, "贴纸 / 表情包"),

    /**
     * 文件 / 二进制（200-299）
     */
    FILE(200, "文件（通用）"),
    ARCHIVE(201, "压缩包"),
    DOCUMENT(202, "文档（pdf/doc/xlsx 等）"),

    /**
     * 富媒体 / 结构化内容（300-399）
     */
    LOCATION(300, "位置 / 地理位置信息"),
    LOCATION_SHARE(301, "实时位置共享信令（发起/结束卡片，房间状态在 im-lbs Redis）"),
    CONTACT_CARD(310, "名片 / 联系人卡片"),
    URL_PREVIEW(320, "链接预览（网页摘要）"),
    POLL(330, "投票 / 问卷"),
    FORWARD(340, "转发内容（封装）"),

    /**
     * 群组（400-499）
     * 注：群组操作类型通过 GroupOperationMessageBody.operationType 细分
     */
    CREATE_GROUP(400, "创建群组"),
    INVITE_TO_GROUP(401, "群组邀请"),
    JOIN_GROUP(402, "成员加入群组"),
    LEAVE_GROUP(403, "主动退出群组"),
    KICK_FROM_GROUP(404, "移除群成员"),
    PROMOTE_TO_ADMIN(405, "设置管理员"),
    DEMOTE_FROM_ADMIN(406, "取消管理员"),
    TRANSFER_GROUP_OWNER(407, "移交群主"),
    SET_GROUP_INFO(408, "修改群信息"),
    SET_GROUP_ANNOUNCEMENT(409, "设置群公告"),
    SET_GROUP_JOIN_MODE(410, "设置群加入方式"),
    APPROVE_JOIN_REQUEST(411, "批准入群申请"),
    REJECT_JOIN_REQUEST(412, "拒绝入群申请"),
    JOIN_APPROVE_GROUP(413, "群组加入审批"),
    JOIN_APPROVE_RESULT_GROUP(414, "群组加入审批结果"),
    MUTE_MEMBER(415, "单人禁言"),
    UNMUTE_MEMBER(416, "取消禁言"),
    MUTE_ALL(417, "全员禁言"),
    UNMUTE_ALL(418, "取消全员禁言"),
    SET_MEMBER_ROLE(419, "设置群成员角色"),
    REMOVE_GROUP(420, "解散/删除群组"),
    GROUP_OPERATION(421, "群组操作（通用）"),
    // 群内昵称变更不设 1005 类型：1005 会落库为真实群消息、占会话 sequence，还经 updateChatView
    // 顶掉会话摘要并给接收方未读 +1——对「改个昵称」而言是噪音（红点点进去却没有新消息）。
    // 故它走业务通知轨 group.member.updated（不产生消息），详见 NotificationEventType 双轨约定。

    /**
     * 消息操作 (450-499)
     * 注：回复/引用不占内容类型——由消息体内嵌 replyMessage(ReplyMessageInfo) 承载；转发用 FORWARD(340)。
     * 故不设 REPLY_MESSAGE/MESSAGE_QUOTE/FORWARD_MESSAGE，避免与既有机制重复。
     */
    SEND_MESSAGE(450, "发送消息"),
    EDIT_MESSAGE(451, "编辑消息"),
    DELETE_MESSAGE(452, "删除消息"),
    RECALL_MESSAGE(453, "撤回消息"),
    MARK_READ(456, "已读回执"),
    TYPING(457, "正在输入"),
    MERGE_MESSAGE(459, "合并消息"),


    /**
     * 其它 / 保留
     */
    COMPLEX(500, "混合消息（多类型组合）"),

    /**
     * 音视频通话（600-699）
     * 注：600 是通话<b>结束后</b>留在会话里的记录气泡（对标微信"通话时长 03:21 / 已取消"），
     * 由 im-live 在房间关闭时经 MessageDubboService 下发；通话过程中的呼叫/接听/拒绝等
     * 属于实时信令（CallType 701-708），不落会话历史，不在本枚举内。
     */
    CALL_RECORD(600, "通话记录"),


    /**
     * 未知类型（保底）
     */
    UNKNOWN(999, "未知类型（保底）");

    /** code -> 枚举 的快速查找表（初始化一次），与 IMessageType 对称 */
    private static final Map<Integer, IMessageContentType> CODE_MAP =
            Stream.of(values()).collect(Collectors.toMap(IMessageContentType::getCode, e -> e));

    private Integer code;

    private String desc;

    public static IMessageContentType getByCode(Integer code) {
        // O(1) 查找（原 O(n) 遍历冗余）；未命中返回 null 语义不变
        return code == null ? null : CODE_MAP.get(code);
    }

}
