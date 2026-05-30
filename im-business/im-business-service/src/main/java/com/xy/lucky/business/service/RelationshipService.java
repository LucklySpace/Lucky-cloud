package com.xy.lucky.business.service;

import com.xy.lucky.business.domain.dto.FriendDto;
import com.xy.lucky.business.domain.dto.FriendRequestDto;
import com.xy.lucky.business.domain.vo.FriendVo;

import java.util.List;

/**
 * 关系服务。
 * 负责好友、群组联系人以及好友申请相关查询与处理。
 */
public interface RelationshipService {

    /**
     * 查询联系人列表。
     *
     * @param userId   用户 ID
     * @param sequence 增量游标
     * @return 联系人列表
     */
    List<?> contacts(Long userId, Long sequence);

    /**
     * 查询用户加入的群组列表。
     *
     * @param userId 用户 ID
     * @return 群组列表
     */
    List<?> groups(Long userId);

    /**
     * 查询收到的好友申请列表。
     *
     * @param userId 用户 ID
     * @return 申请列表
     */
    List<?> newFriends(Long userId);

    /**
     * 查询单个好友资料。
     *
     * @param friendDto 查询条件
     * @return 好友资料
     */
    FriendVo getFriendInfo(FriendDto friendDto);

    /**
     * 按关键字搜索可添加的好友列表。
     *
     * @param friendDto 查询条件
     * @return 好友候选列表
     */
    List<?> getFriendInfoList(FriendDto friendDto);

    /**
     * 发起好友申请。
     *
     * @param friendRequestDto 申请参数
     * @return 申请单号
     */
    String addFriend(FriendRequestDto friendRequestDto);

    /**
     * 审批好友申请。
     *
     * @param friendRequestDto 审批参数
     */
    void approveFriend(FriendRequestDto friendRequestDto);

    /**
     * 删除双向好友关系。
     *
     * @param friendDto 删除参数
     */
    void delFriend(FriendDto friendDto);

    /**
     * 更新好友备注。
     *
     * @param friendDto 更新参数
     * @return 是否成功
     */
    Boolean updateFriendRemark(FriendDto friendDto);
}
