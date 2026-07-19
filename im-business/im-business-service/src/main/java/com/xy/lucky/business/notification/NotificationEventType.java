package com.xy.lucky.business.notification;

import com.xy.lucky.core.constants.IMConstant;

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
 *
 * <p><b>「1005 无法覆盖」的两种情形</b>（判断新事件走哪轨时按此对号入座）：
 * <ol>
 *   <li><i>私有字段</i>——1005 是全群扇出且消息落库，别人拉历史照样看得到，天然无法承载「只有本人可见」的
 *       语义（好友备注/群备注/会话设置）。这类只广播本人多端。</li>
 *   <li><i>不该产生「灰条 + 未读」的公开变更</i>——1005 必然落库成真实群消息：占会话 sequence，并经
 *       {@code updateChatView} 顶掉会话摘要、给每个接收方未读 +1。像「改群内昵称」这种高频小事，
 *       代价是群里冒红点、点进去却没有新消息，故改走业务通知轨（见 {@link #GROUP_MEMBER_UPDATED}）。
 *       注意：把 1005 的 {@code toList} 收窄并不能解决——它只挡实时推送，挡不住落库与历史可见。</li>
 * </ol>
 */
public enum NotificationEventType {

    // —— 好友 ——
    FRIEND_REQUEST_CREATED("friend.request.created"),
    FRIEND_REQUEST_HANDLED("friend.request.handled"),
    FRIEND_RELATION_CREATED("friend.relation.created"),
    FRIEND_RELATION_REMOVED("friend.relation.removed"),
    /** 拉黑/解除拉黑：只广播给操作者本人的多端（拉黑单向，对方不应感知） */
    FRIEND_BLACKLIST_CHANGED("friend.blacklist.changed"),
    /** 改好友备注：备注私有，只广播给操作者本人的多端（对方不应感知自己被备注成什么） */
    FRIEND_REMARK_UPDATED("friend.remark.updated"),

    // —— 群组：业务通知轨仍发射（名单级/无 1005 孪生）——
    GROUP_CREATED("group.created"),
    GROUP_DISMISSED("group.dismissed"),
    GROUP_INFO_UPDATED("group.info.updated"),
    // 批量加入，但归属 group.member.* 家族，与 removed 保持前缀一致，客户端统一命中刷新成员
    GROUP_MEMBERS_ADDED("group.member.added"),
    // 仅定向通知被移出/退群的当事人本人（其已不在群扇出内）
    GROUP_MEMBER_REMOVED("group.member.removed"),
    /**
     * 改群备注（im_group_member.remark）：备注是<b>私有</b>的，每个成员各自一份、只有本人可见，
     * 故只广播给操作者本人的多端。这不违反双轨约定——1005 是<i>全群</i>扇出，天然无法承载私有字段，
     * 即「无 1005 孪生」，与 FRIEND_REMARK_UPDATED / CONVERSATION_SETTING_UPDATED 同属多端同步族。
     * 注意与 group.info.updated 区分：后者是全群共享的群名称/群简介，走全群广播。
     */
    GROUP_REMARK_UPDATED("group.remark.updated"),
    /**
     * 改群内昵称（im_group_member.nickname_ingroup）：昵称<b>公开</b>、全群可见，故全群广播；
     * 但不走 1005——那会给全群冒未读红点、顶掉会话摘要，而改昵称不该留灰条（见类注释情形 2）。
     * 属 group.member.* 家族，三端本就按该前缀刷成员列表，无需新契约。
     * 注意与 {@link #GROUP_REMARK_UPDATED} 区分：那是私有备注，只同步本人多端。
     */
    GROUP_MEMBER_UPDATED("group.member.updated"),
    // 邀请「创建」改由 401 INVITE_TO_GROUP 单聊消息投递给被邀请人（驱动审批气泡），业务通知轨不再发射；保留为共享词汇
    GROUP_INVITE_CREATED("group.invite.created"),
    GROUP_INVITE_HANDLED("group.invite.handled"),
    GROUP_JOIN_REQUEST_CREATED("group.join.request.created"),

    // —— 设备：多端同步（同一业主的多设备）——
    /**
     * 本人的在线设备发生变化（某端登录接入 / 断开）：只广播给<b>本人其余在线端</b>，
     * 收到即重拉「已登录设备」列表。设备构成是私有信息，天然无 1005 孪生。
     *
     * <p><b>发射方是 im-connect 而非 im-business</b>——只有连接层知道谁连上/断开了；
     * 取值以 {@link com.xy.lucky.core.constants.IMConstant#EVENT_DEVICE_ONLINE_CHANGED} 为准，
     * 此处引用同一常量，保证连接层与词汇表不会各写各的。
     *
     * <p>不持久化：离线期间攒下的「某端上线了」重放出来毫无意义，只会让列表抖动。
     */
    DEVICE_ONLINE_CHANGED(IMConstant.EVENT_DEVICE_ONLINE_CHANGED),

    // —— 会话：多端同步（同一业主的多设备）——
    // 业主在某端改会话设置/新建/清空 → 广播给该业主全部在线端，其余端据前缀刷新本地会话列表。
    CONVERSATION_SETTING_UPDATED("conversation.setting.updated"),
    CONVERSATION_CREATED("conversation.created"),
    CONVERSATION_CLEARED("conversation.cleared"),

    // —— 群组 [1005 轨]：状态突变改由 GROUP_OPERATION 就地下发，业务侧不再发射，保留为前后端共享词汇 ——
    GROUP_SETTING_UPDATED("group.setting.updated"),
    GROUP_ANNOUNCEMENT_UPDATED("group.announcement.updated"),
    GROUP_MEMBER_LEFT("group.member.left"),
    GROUP_OWNER_TRANSFERRED("group.owner.transferred"),

    // —— 个人资料：只广播给本人多端做同步（不向好友扇出，好友端惰性下次拉联系人时更新）——
    USER_PROFILE_UPDATED("user.profile.updated");

    private final String type;

    NotificationEventType(String type) {
        this.type = type;
    }

    /** 与客户端约定的点分事件名。 */
    public String type() {
        return type;
    }
}
