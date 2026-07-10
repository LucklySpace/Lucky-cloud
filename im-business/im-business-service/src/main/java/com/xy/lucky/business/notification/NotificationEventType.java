package com.xy.lucky.business.notification;

/**
 * 业务实时通知的事件类型（点分命名空间）——通知链路的<b>单一事实源</b>。
 *
 * <p>取值即与客户端约定的 {@code eventType} 契约（客户端按前缀 {@code friend.request.* /
 * friend.relation.* / group.*} 决定刷新哪个本地列表）。此前散落为魔法字符串，现集中于此，
 * 新增/调整通知类型只改这里，前后端一处对齐。
 *
 * <p><b>群通知双轨约定（单轨收敛后）：</b>群成员/详情的<i>状态突变</i>（禁言/角色/群主/公告/加入方式/
 * 退群/踢人对剩余成员）一律由可靠的 {@code 1005 GROUP_OPERATION} 群消息就地下发，业务通知轨<b>不再广播</b>；
 * 业务通知轨只保留 1005 无法覆盖的<i>名单级/无孪生</i>事件：建群、加成员、改群资料、解散，以及对已脱离
 * 群消息扇出的当事人（被踢/退群者）的定向通知。下面标注 {@code [1005 轨]} 的类型保留为共享词汇，业务侧不再发射。
 */
public enum NotificationEventType {

    // —— 好友 ——
    FRIEND_REQUEST_CREATED("friend.request.created"),
    FRIEND_REQUEST_HANDLED("friend.request.handled"),
    FRIEND_RELATION_CREATED("friend.relation.created"),
    FRIEND_RELATION_REMOVED("friend.relation.removed"),

    // —— 群组：业务通知轨仍发射（名单级/无 1005 孪生）——
    GROUP_CREATED("group.created"),
    GROUP_DISMISSED("group.dismissed"),
    GROUP_INFO_UPDATED("group.info.updated"),
    // 批量加入，但归属 group.member.* 家族，与 removed 保持前缀一致，客户端统一命中刷新成员
    GROUP_MEMBERS_ADDED("group.member.added"),
    // 仅定向通知被移出/退群的当事人本人（其已不在群扇出内）
    GROUP_MEMBER_REMOVED("group.member.removed"),
    // 邀请「创建」改由 401 INVITE_TO_GROUP 单聊消息投递给被邀请人（驱动审批气泡），业务通知轨不再发射；保留为共享词汇
    GROUP_INVITE_CREATED("group.invite.created"),
    GROUP_INVITE_HANDLED("group.invite.handled"),
    GROUP_JOIN_REQUEST_CREATED("group.join.request.created"),

    // —— 群组 [1005 轨]：状态突变改由 GROUP_OPERATION 就地下发，业务侧不再发射，保留为前后端共享词汇 ——
    GROUP_SETTING_UPDATED("group.setting.updated"),
    GROUP_ANNOUNCEMENT_UPDATED("group.announcement.updated"),
    GROUP_MEMBER_LEFT("group.member.left"),
    GROUP_MEMBER_UPDATED("group.member.updated"),
    GROUP_OWNER_TRANSFERRED("group.owner.transferred");

    private final String type;

    NotificationEventType(String type) {
        this.type = type;
    }

    /** 与客户端约定的点分事件名。 */
    public String type() {
        return type;
    }
}
