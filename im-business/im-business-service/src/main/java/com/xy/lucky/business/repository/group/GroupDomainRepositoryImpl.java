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
import com.xy.lucky.rpc.api.database.group.*;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import com.xy.lucky.rpc.api.oss.media.MediaDubboService;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;

import java.util.List;

/**
 * {@link GroupDomainRepository} 的默认实现。
 */
@Repository
public class GroupDomainRepositoryImpl implements GroupDomainRepository {

    @DubboReference
    private ImUserDataDubboService userDataDubboService;
    @DubboReference
    private ImGroupDubboService groupDubboService;
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;
    @DubboReference
    private ImGroupInviteRequestDubboService groupInviteRequestDubboService;
    @DubboReference
    private ImGroupExtDubboService groupExtDubboService;
    @DubboReference
    private ImGroupNoticeDubboService groupNoticeDubboService;
    @DubboReference
    private MediaDubboService mediaDubboService;
    @DubboReference
    private MessageDubboService messageDubboService;

    @Override
    public ImGroupPo queryGroup(Long groupId) {
        return groupDubboService.queryOne(groupId);
    }

    @Override
    public boolean modifyGroup(ImGroupPo po) {
        return groupDubboService.modify(po);
    }

    @Override
    public Boolean createGroup(ImGroupPo po) {
        return groupDubboService.create(po);
    }

    @Override
    public Boolean removeGroup(Long groupId) {
        return groupDubboService.removeOne(groupId);
    }

    @Override
    public List<ImGroupMemberPo> listGroupMembers(Long groupId) {
        return groupMemberDubboService.queryList(groupId);
    }

    @Override
    public ImGroupMemberPo findGroupMember(Long groupId, Long userId) {
        return groupMemberDubboService.queryOne(groupId, userId);
    }

    @Override
    public List<ImGroupMemberPo> listMemberRowsOfUser(Long userId, List<Long> groupIds) {
        return groupMemberDubboService.queryByUserAndGroups(userId, groupIds);
    }

    @Override
    public Boolean removeGroupMemberByPk(Long memberPk) {
        return groupMemberDubboService.removeOne(memberPk);
    }

    @Override
    public boolean modifyGroupMember(ImGroupMemberPo po) {
        return groupMemberDubboService.modify(po);
    }

    @Override
    public boolean updateGroupMemberProfile(Long groupId, Long userId, String groupNickname, String remark) {
        return Boolean.TRUE.equals(
                groupMemberDubboService.updateMemberProfile(groupId, userId, groupNickname, remark));
    }

    @Override
    public Boolean createGroupMembersBatch(List<ImGroupMemberPo> members) {
        return groupMemberDubboService.createBatch(members);
    }

    @Override
    public void removeGroupMembersByGroup(Long groupId) {
        groupMemberDubboService.removeByGroupId(groupId);
    }

    @Override
    public Long countGroupMembers(Long groupId) {
        return groupMemberDubboService.countByGroupId(groupId);
    }

    @Override
    public Boolean createInviteRequestsBatch(List<ImGroupInviteRequestPo> requests) {
        return groupInviteRequestDubboService.createBatch(requests);
    }

    @Override
    public ImGroupInviteRequestPo findInviteRequest(Long requestId) {
        return groupInviteRequestDubboService.queryOne(requestId);
    }

    @Override
    public Boolean modifyInviteRequest(ImGroupInviteRequestPo po) {
        return groupInviteRequestDubboService.modify(po);
    }

    @Override
    public Boolean createInviteRequest(ImGroupInviteRequestPo po) {
        return groupInviteRequestDubboService.create(po);
    }

    @Override
    public List<ImGroupInviteRequestPo> listInviteRequests(Long groupId, Short status) {
        return groupInviteRequestDubboService.queryList(groupId, status, null);
    }

    @Override
    public int modifyPendingInviteRequestsByGroup(Long groupId, Short toStatus, Long operatorId) {
        Integer affected = groupInviteRequestDubboService.modifyPendingStatusByGroup(groupId, toStatus, operatorId);
        return affected == null ? 0 : affected;
    }

    @Override
    public Boolean createGroupExt(ImGroupExtPo po) {
        return groupExtDubboService.create(po);
    }

    @Override
    public Boolean createOrModifyGroupExt(ImGroupExtPo po) {
        return groupExtDubboService.createOrModify(po);
    }

    @Override
    public void removeGroupExt(Long groupId) {
        groupExtDubboService.removeOne(groupId);
    }

    @Override
    public ImGroupExtPo queryGroupExt(Long groupId) {
        return groupExtDubboService.queryOne(groupId);
    }

    @Override
    public List<ImGroupExtPo> listGroupExtByIds(List<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return List.of();
        }
        List<ImGroupExtPo> list = groupExtDubboService.queryByGroupIds(groupIds);
        return list == null ? List.of() : list;
    }

    @Override
    public List<ImGroupNoticePo> listGroupNotices(Long groupId) {
        return groupNoticeDubboService.queryList(groupId);
    }

    @Override
    public Boolean removeGroupNotice(Long id) {
        return groupNoticeDubboService.removeOne(id);
    }

    @Override
    public ImGroupNoticePo queryTopGroupNotice(Long groupId) {
        return groupNoticeDubboService.queryTopOne(groupId);
    }

    @Override
    public List<ImGroupNoticePo> listTopGroupNoticesByIds(List<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return List.of();
        }
        List<ImGroupNoticePo> list = groupNoticeDubboService.queryTopByGroupIds(groupIds);
        return list == null ? List.of() : list;
    }

    @Override
    public Boolean createGroupNotice(ImGroupNoticePo po) {
        return groupNoticeDubboService.create(po);
    }

    @Override
    public Boolean modifyGroupNotice(ImGroupNoticePo po) {
        return groupNoticeDubboService.modify(po);
    }

    @Override
    public List<ImUserDataPo> listUsersByIds(List<Long> userIds) {
        return userDataDubboService.queryListByIds(userIds);
    }

    @Override
    public ImUserDataPo findUser(Long userId) {
        return userDataDubboService.queryOne(userId);
    }

    @Override
    public FileVo uploadGroupAvatarFile(String filename, String contentType, byte[] bytes) {
        return mediaDubboService.uploadAvatar(filename, contentType, bytes);
    }

    @Override
    public void sendGroupMessage(IMGroupMessage message) {
        messageDubboService.sendGroupMessage(message);
    }

    @Override
    public void sendSingleMessage(IMSingleMessage message) {
        messageDubboService.sendSingleMessage(message);
    }

    @Override
    public void sendGroupAction(IMGroupAction action) {
        messageDubboService.sendGroupAction(action);
    }
}
