package com.xy.lucky.rpc.api.database.group;

import com.xy.lucky.domain.po.ImGroupMemberPo;

import java.util.List;

/**
 * 群成员Dubbo服务接口
 */
public interface ImGroupMemberDubboService {

    /**
     * 获取群成员列表
     *
     * @param groupId 群id
     * @return 群成员集合
     */
    List<ImGroupMemberPo> queryList(Long groupId);

    /**
     * 获取单个群成员
     *
     * @param groupId  群id
     * @param memberId 成员id
     * @return 单个群成员
     */
    ImGroupMemberPo queryOne(Long groupId, Long userId);

    /**
     * 按角色查询群成员
     *
     * @param groupId 群id
     * @param role    角色
     * @return 群成员集合
     */
    List<ImGroupMemberPo> queryByRole(Long groupId, Short groupRole);

    /**
     * 群成员退出群聊
     *
     * @param memberId 成员id
     * @return 是否成功
     */
    Boolean removeOne(Long id);

    /**
     * 删除群所有成员
     *
     * @param groupId 群id
     * @return 是否成功
     */
    Boolean removeByGroupId(Long groupId);

    /**
     * 添加群成员
     *
     * @param groupMember 群成员信息
     * @return 是否成功
     */
    Boolean create(ImGroupMemberPo groupMember);

    /**
     * 修改群成员信息
     *
     * @param groupMember 群成员信息
     * @return 是否成功
     */
    Boolean modify(ImGroupMemberPo groupMember);

    /**
     * 批量修改群成员信息
     *
     * @param groupMemberList 群成员信息列表
     * @return 是否成功
     */
    Boolean modifyBatch(List<ImGroupMemberPo> groupMemberList);

    /**
     * 批量插入群成员
     *
     * @param groupMemberList 群成员信息
     * @return 是否成功
     */
    Boolean createBatch(List<ImGroupMemberPo> groupMemberList);

    /**
     * 统计群成员数量
     *
     * @param groupId 群id
     * @return 成员数量
     */
    Long countByGroupId(Long groupId);
}
