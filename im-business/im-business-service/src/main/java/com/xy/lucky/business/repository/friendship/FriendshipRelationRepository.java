package com.xy.lucky.business.repository.friendship;

import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;

import java.util.List;

/**
 * 好友关系与好友申请、用户搜索相关的持久化网关。
 *
 * <p>支撑 IM「关系链」：好友列表增量、入群/好友申请、关键词找人等。
 */
public interface FriendshipRelationRepository {

    List<ImFriendshipPo> listFriendships(Long userId, Long sequence);

    List<ImFriendshipRequestPo> listFriendshipRequests(Long userId, Long sequence);

    ImFriendshipPo findFriendship(Long userId, Long friendId);

    /** 批量查关系行（用于黑名单页取备注——被拉黑者未必是好友，故不能复用好友列表）。 */
    List<ImFriendshipPo> listFriendshipsByIds(Long userId, List<Long> friendIds);

    /**
     * 更新好友备注（私有，仅 userId 本人可见）。
     *
     * @param remark 备注；null 表示清空
     */
    boolean updateFriendRemark(Long userId, Long friendId, String remark);

    boolean removeFriendship(Long userId, Long friendId);

    boolean createFriendship(ImFriendshipPo po);

    // ==================== 黑名单（单向：userId 拉黑 targetId） ====================

    /** 查询 userId 的黑名单（不含已到期的临时拉黑）。 */
    List<ImFriendBlacklistPo> listBlacklist(Long userId);

    /** 查询单条拉黑记录，未拉黑返回 null。 */
    ImFriendBlacklistPo findBlacklist(Long userId, Long targetId);

    /** 批量取出 targetIds 中被 userId 拉黑的那些 id（联系人列表一次性过滤用）。 */
    List<Long> listBlockedIds(Long userId, List<Long> targetIds);

    /** 新增拉黑。 */
    boolean createBlacklist(ImFriendBlacklistPo po);

    /** 解除拉黑。 */
    boolean removeBlacklist(Long userId, Long targetId);

    ImFriendshipRequestPo findFriendshipRequestByApplyId(Long applyId);

    ImFriendshipRequestPo findPendingFriendRequest(Long fromId, Long toId);

    boolean createFriendshipRequest(ImFriendshipRequestPo po);

    boolean modifyFriendshipRequestStatus(Long id, Short status);

    List<ImGroupPo> listGroupsByUser(Long userId);

    ImUserDataPo findUserData(Long userId);

    List<ImUserDataPo> listUserDataByIds(List<Long> userIds);

    List<ImUserDataPo> searchUserDataByKeyword(String keyword);
}
