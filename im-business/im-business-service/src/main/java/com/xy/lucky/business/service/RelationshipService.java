package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;

/**
 * 关系链服务：入参 API DTO，出参 API VO。
 */
public interface RelationshipService {

    /**
     * 好友列表（可增量）。{@code sequence} 为客户端游标（上次拉取到的最大 {@code FriendProfileVo.sequence}，
     * 即关系行 {@code update_time} 的 epoch 毫秒），传 null 全量。
     *
     * <p><b>当前增量语义只表达「新增/变更」，不表达删除态</b>：被删/被拉黑的好友只是不再出现在结果里，
     * 客户端无法仅凭增量结果感知移除，需依赖 FRIEND_RELATION_REMOVED / FRIEND_BLACKLIST_CHANGED 通知或全量拉取兜底。
     */
    ContactsListVo contacts(Long userId, Long sequence);

    GroupsListVo groups(Long userId);

    NewFriendsListVo newFriends(Long userId);

    FriendProfileVo getFriendInfo(FriendDetailQueryDto request);

    FriendSearchListVo getFriendInfoList(FriendSearchDto request);

    String addFriend(FriendAddDto request);

    /**
     * 审批好友申请。{@code approverId} 为网关可信当前用户，服务内校验其必须是该请求的收件人，防越权审批。
     */
    void approveFriend(FriendApproveDto request, Long approverId);

    void delFriend(FriendDeleteDto request);

    BooleanResultVo updateFriendRemark(FriendRemarkUpdateDto request);

    /** 黑名单列表（仅自己可见）。 */
    BlacklistVo blacklist(Long userId);

    /** 拉黑：单向，对方无感知；被拉黑者会从自己的联系人列表中隐藏。 */
    BooleanResultVo blockFriend(FriendBlockDto request);

    /** 解除拉黑。 */
    BooleanResultVo unblockFriend(FriendBlockDto request);
}
