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
     * 批量查某用户在多个群中的成员行（用于「我的群列表」一次性取出本人的群备注/群昵称，避免 N 次回源）。
     *
     * @param userId   用户ID
     * @param groupIds 群ID列表
     * @return 成员行；groupIds 为空时返回空列表
     */
    List<ImGroupMemberPo> queryByUserAndGroups(Long userId, List<Long> groupIds);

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
     * <p>注意：走 copyNonNullProperties 合并，null 字段会被跳过，只能用于「设值」
     * 不能用于「清空」。需要清空语义时见 {@link #updateMemberProfile(Long, Long, String, String)}。
     *
     * @param groupMember 群成员信息
     * @return 是否成功
     */
    Boolean modify(ImGroupMemberPo groupMember);

    /**
     * 更新成员自己的群内昵称 / 群备注（成员自助修改，一次原子 UPDATE）。
     *
     * <p>单独成方法而非复用 {@link #modify}：后者按 copyNonNullProperties 合并、且全局
     * {@code field-strategy: NOT_EMPTY}，null/"" 一律跳过，导致「清空昵称/备注」写不进去。
     * 本方法用显式 {@code lambdaUpdate().set(...)}，空串会真正落库为 NULL。
     *
     * <p>入参采用 PATCH 语义（两个字段独立生效）：
     * <ul>
     *   <li>{@code null} —— 本次不改该字段</li>
     *   <li>空白串 —— 清空该字段（落库 NULL）</li>
     *   <li>其它 —— 写入该值</li>
     * </ul>
     *
     * @param groupId       群ID
     * @param userId        成员用户ID（改的是此人自己的行）
     * @param groupNickname 群内昵称（公开）；null 表示不改，空白表示清空
     * @param remark        群备注（私有）；null 表示不改，空白表示清空
     * @return 是否更新成功；两个字段都为 null（无事可做）时返回 true
     */
    Boolean updateMemberProfile(Long groupId, Long userId, String groupNickname, String remark);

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
