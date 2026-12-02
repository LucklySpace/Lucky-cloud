package com.xy.lucky.business.repository.group;

import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;

import java.util.List;

/**
 * 群组域持久化与出站消息网关。
 *
 * <p>聚合群资料、成员、邀请、扩展字段、公告以及消息总线发送能力，
 * 将 {@link com.xy.lucky.business.service.impl.GroupServiceImpl} 中的 RPC 访问集中管理，
 * 便于并发场景下的复用、熔断治理与单元测试替换。
 */
public interface GroupDomainRepository {

    // --- 群主体 ---

    ImGroupPo queryGroup(Long groupId);

    boolean modifyGroup(ImGroupPo po);

    Boolean createGroup(ImGroupPo po);

    Boolean removeGroup(Long groupId);

    // --- 群成员 ---

    List<ImGroupMemberPo> listGroupMembers(Long groupId);

    ImGroupMemberPo findGroupMember(Long groupId, Long userId);

    /** 批量查某用户在多个群中的成员行（「我的群列表」取本人群备注用，一次查完不做 N 次回源）。 */
    List<ImGroupMemberPo> listMemberRowsOfUser(Long userId, List<Long> groupIds);

    Boolean removeGroupMemberByPk(Long memberPk);

    boolean modifyGroupMember(ImGroupMemberPo po);

    /**
     * 成员自助更新群内昵称（公开）/ 群备注（私有）。PATCH 语义：null 不改，空白清空。
     * 与 {@link #modifyGroupMember} 分开：后者跳过 null/""，清空写不进去。
     */
    boolean updateGroupMemberProfile(Long groupId, Long userId, String groupNickname, String remark);

    Boolean createGroupMembersBatch(List<ImGroupMemberPo> members);

    void removeGroupMembersByGroup(Long groupId);

    Long countGroupMembers(Long groupId);

    // --- 邀请 ---

    Boolean createInviteRequestsBatch(List<ImGroupInviteRequestPo> requests);

    ImGroupInviteRequestPo findInviteRequest(Long requestId);

    Boolean modifyInviteRequest(ImGroupInviteRequestPo po);

    Boolean createInviteRequest(ImGroupInviteRequestPo po);

    List<ImGroupInviteRequestPo> listInviteRequests(Long groupId, Short status);

    /** 批量把某群「待处理」申请置为目标状态（解散群时一次性拒绝），返回受影响行数。 */
    int modifyPendingInviteRequestsByGroup(Long groupId, Short toStatus, Long operatorId);

    // --- 群扩展 ---

    Boolean createGroupExt(ImGroupExtPo po);

    Boolean createOrModifyGroupExt(ImGroupExtPo po);

    void removeGroupExt(Long groupId);

    ImGroupExtPo queryGroupExt(Long groupId);

    /** 批量取群扩展（群列表用，消灭逐群 N+1）。 */
    List<ImGroupExtPo> listGroupExtByIds(List<Long> groupIds);

    // --- 公告 ---

    List<ImGroupNoticePo> listGroupNotices(Long groupId);

    Boolean removeGroupNotice(Long id);

    ImGroupNoticePo queryTopGroupNotice(Long groupId);

    /** 批量取各群置顶公告（群列表用，消灭逐群 N+1）。 */
    List<ImGroupNoticePo> listTopGroupNoticesByIds(List<Long> groupIds);

    Boolean createGroupNotice(ImGroupNoticePo po);

    Boolean modifyGroupNotice(ImGroupNoticePo po);

    // --- 用户资料（邀请卡片、系统消息文案等） ---

    List<ImUserDataPo> listUsersByIds(List<Long> userIds);

    ImUserDataPo findUser(Long userId);

    // --- 媒体 ---

    FileVo uploadGroupAvatarFile(String filename, String contentType, byte[] bytes);

    // --- 消息下发 ---

    void sendGroupMessage(IMGroupMessage message);

    void sendSingleMessage(IMSingleMessage message);

    void sendGroupAction(IMGroupAction action);
}
