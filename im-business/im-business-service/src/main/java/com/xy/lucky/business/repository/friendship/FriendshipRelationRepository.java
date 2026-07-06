package com.xy.lucky.business.repository.friendship;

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

    boolean removeFriendship(Long userId, Long friendId);

    boolean createFriendship(ImFriendshipPo po);

    ImFriendshipRequestPo findFriendshipRequestByApplyId(Long applyId);

    ImFriendshipRequestPo findPendingFriendRequest(Long fromId, Long toId);

    boolean createFriendshipRequest(ImFriendshipRequestPo po);

    boolean modifyFriendshipRequestStatus(Long id, Short status);

    List<ImGroupPo> listGroupsByUser(Long userId);

    ImUserDataPo findUserData(Long userId);

    List<ImUserDataPo> listUserDataByIds(List<Long> userIds);

    List<ImUserDataPo> searchUserDataByKeyword(String keyword);
}
