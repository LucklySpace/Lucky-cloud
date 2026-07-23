package com.xy.lucky.system.function.group.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.system.framework.common.dto.AdminStatusRequest;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.group.convert.GroupAdminConvert;
import com.xy.lucky.system.function.group.domain.ImGroupForbidPo;
import com.xy.lucky.system.function.group.domain.ImGroupMemberLogPo;
import com.xy.lucky.system.function.group.domain.ImGroupMemberPolicyPo;
import com.xy.lucky.system.function.group.dto.GroupDetailVo;
import com.xy.lucky.system.function.group.dto.GroupForbidQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberLogQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberPolicyQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberQuery;
import com.xy.lucky.system.function.group.dto.GroupQuery;
import com.xy.lucky.system.function.group.dto.GroupRequestQuery;
import com.xy.lucky.system.function.group.mapper.ImGroupAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupExtAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupForbidAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupInviteRequestAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupMemberAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupMemberLogAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupMemberPolicyAdminMapper;
import com.xy.lucky.system.function.group.mapper.ImGroupNoticeAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ImGroupAdminService {

    private final ImGroupAdminMapper groupMapper;
    private final ImGroupExtAdminMapper groupExtMapper;
    private final ImGroupMemberAdminMapper groupMemberMapper;
    private final ImGroupInviteRequestAdminMapper groupInviteRequestMapper;
    private final ImGroupNoticeAdminMapper groupNoticeMapper;
    private final ImGroupForbidAdminMapper groupForbidMapper;
    private final ImGroupMemberLogAdminMapper groupMemberLogMapper;
    private final ImGroupMemberPolicyAdminMapper groupMemberPolicyMapper;
    private final GroupMemberPolicyPublisher memberPolicyPublisher;
    private final GroupAdminConvert groupAdminConvert;

    public Page<ImGroupPo> pageGroups(GroupQuery query) {
        QueryWrapper<ImGroupPo> wrapper = new QueryWrapper<ImGroupPo>()
                .eq(query.ownerId() != null, "owner_id", query.ownerId())
                .eq(query.groupType() != null, "group_type", query.groupType())
                .eq(query.status() != null, "group_status", query.status())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "group_name", "group_remark");
        return AdminPageSupport.page(groupMapper, wrapper, query);
    }

    public GroupDetailVo detail(Long groupId) {
        List<ImGroupMemberPo> managers = groupMemberMapper.selectList(new QueryWrapper<ImGroupMemberPo>()
                .eq("group_id", groupId)
                .in("group_role", List.of(1, 2))
                .eq("member_status", 1)
                .orderByAsc("group_role")
                .last("LIMIT 20"));
        return new GroupDetailVo(
                groupAdminConvert.toVo(groupMapper.selectById(groupId)),
                groupAdminConvert.toVo(groupExtMapper.selectById(groupId)),
                managers.stream().map(groupAdminConvert::toVo).toList()
        );
    }

    public List<LookupOption> lookupGroups(String keyword) {
        QueryWrapper<ImGroupPo> wrapper = new QueryWrapper<ImGroupPo>()
                .select("group_id", "group_name", "member_count")
                .orderByDesc("create_time")
                .last("LIMIT 20");
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> {
                if (keyword.matches("\\d+")) {
                    q.eq("group_id", Long.valueOf(keyword)).or();
                }
                q.like("group_name", keyword).or().like("group_remark", keyword);
            });
        }
        return groupMapper.selectList(wrapper).stream()
                .map(group -> new LookupOption(group.getGroupId(), formatGroupOption(group)))
                .toList();
    }

    private String formatGroupOption(ImGroupPo group) {
        String name = StringUtils.hasText(group.getGroupName()) ? group.getGroupName() : "未命名群";
        String members = group.getMemberCount() == null ? "" : " / " + group.getMemberCount() + "人";
        return name + members + " (" + group.getGroupId() + ")";
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveGroup(ImGroupPo request) {
        return request.getGroupId() == null ? groupMapper.insert(request) > 0 : groupMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateGroupStatus(AdminStatusRequest request) {
        ImGroupPo po = groupMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("群不存在");
        }
        po.setGroupStatus(request.status());
        return groupMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveGroupProfile(ImGroupExtPo request) {
        return groupExtMapper.selectById(request.getGroupId()) == null ? groupExtMapper.insert(request) > 0 : groupExtMapper.updateById(request) > 0;
    }

    public Page<ImGroupMemberPo> pageMembers(GroupMemberQuery query) {
        QueryWrapper<ImGroupMemberPo> wrapper = new QueryWrapper<ImGroupMemberPo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.status() != null, "member_status", query.status())
                .eq(query.role() != null, "group_role", query.role())
                .orderByDesc("join_time");
        return AdminPageSupport.page(groupMemberMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveMember(ImGroupMemberPo request) {
        return request.getId() == null ? groupMemberMapper.insert(request) > 0 : groupMemberMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateMemberStatus(AdminStatusRequest request) {
        ImGroupMemberPo po = groupMemberMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("群成员不存在");
        }
        po.setMemberStatus(request.status());
        po.setExitTime(request.status() != 1 ? LocalDateTime.now() : null);
        return groupMemberMapper.updateById(po) > 0;
    }

    public Page<ImGroupInviteRequestPo> pageGroupRequests(GroupRequestQuery query) {
        QueryWrapper<ImGroupInviteRequestPo> wrapper = new QueryWrapper<ImGroupInviteRequestPo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.applyUserId() != null, "apply_user_id", query.applyUserId())
                .eq(query.status() != null, "invite_status", query.status())
                .orderByDesc("create_time");
        return AdminPageSupport.page(groupInviteRequestMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean handleGroupRequest(AdminStatusRequest request) {
        ImGroupInviteRequestPo po = groupInviteRequestMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("入群申请不存在");
        }
        po.setInviteStatus(request.status());
        po.setOperatorId(request.operatorId());
        po.setHandleRemark(request.remark());
        po.setHandleTime(LocalDateTime.now());
        return groupInviteRequestMapper.updateById(po) > 0;
    }

    public Page<ImGroupNoticePo> pageGroupNotices(GroupRequestQuery query) {
        QueryWrapper<ImGroupNoticePo> wrapper = new QueryWrapper<ImGroupNoticePo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .orderByDesc("create_time");
        return AdminPageSupport.page(groupNoticeMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveGroupNotice(ImGroupNoticePo request) {
        return request.getId() == null ? groupNoticeMapper.insert(request) > 0 : groupNoticeMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteGroupNotice(Long id) {
        return groupNoticeMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteGroupNotices(List<Long> ids) {
        return groupNoticeMapper.deleteBatchIds(ids) > 0;
    }

    // ---- 群治理：禁言记录 / 成员变更日志 / 成员策略 ----

    public Page<ImGroupForbidPo> pageForbids(GroupForbidQuery query) {
        QueryWrapper<ImGroupForbidPo> wrapper = new QueryWrapper<ImGroupForbidPo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.status() != null, "forbid_status", query.status())
                .orderByDesc("forbid_time");
        return AdminPageSupport.page(groupForbidMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteForbid(Long id) {
        return groupForbidMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteForbids(List<Long> ids) {
        return groupForbidMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveForbid(ImGroupForbidPo request) {
        if (request.getGroupId() == null || request.getForbidId() == null) {
            throw new IllegalArgumentException("群ID和禁言对象不能为空");
        }
        if (request.getForbidStatus() == null) {
            request.setForbidStatus((short) 1);
        }
        if (request.getForbidTime() == null) {
            request.setForbidTime(LocalDateTime.now());
        }
        return request.getId() == null ? groupForbidMapper.insert(request) > 0 : groupForbidMapper.updateById(request) > 0;
    }

    public Page<ImGroupMemberLogPo> pageMemberLogs(GroupMemberLogQuery query) {
        QueryWrapper<ImGroupMemberLogPo> wrapper = new QueryWrapper<ImGroupMemberLogPo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.changeType() != null, "change_type", query.changeType())
                .eq(query.operatorId() != null, "operator_id", query.operatorId())
                .orderByDesc("create_time");
        return AdminPageSupport.page(groupMemberLogMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteMemberLogs(List<Long> ids) {
        return groupMemberLogMapper.deleteBatchIds(ids) > 0;
    }

    public Page<ImGroupMemberPolicyPo> pageMemberPolicies(GroupMemberPolicyQuery query) {
        QueryWrapper<ImGroupMemberPolicyPo> wrapper = new QueryWrapper<ImGroupMemberPolicyPo>()
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.userId() != null, "user_id", query.userId());
        if (Boolean.TRUE.equals(query.mutedOnly())) {
            wrapper.isNotNull("mute_until").gt("mute_until", LocalDateTime.now());
        }
        wrapper.orderByDesc("update_time");
        return AdminPageSupport.page(groupMemberPolicyMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveMemberPolicy(ImGroupMemberPolicyPo request) {
        if (request.getGroupId() == null || request.getUserId() == null) {
            throw new IllegalArgumentException("群ID和用户ID不能为空");
        }
        if (request.getAllowMute() == null) {
            request.setAllowMute((short) 1);
        }
        if (request.getAllowImage() == null) {
            request.setAllowImage((short) 1);
        }
        if (request.getAllowVoice() == null) {
            request.setAllowVoice((short) 1);
        }
        if (request.getAllowAtAll() == null) {
            request.setAllowAtAll((short) 1);
        }
        if (request.getAllowInvite() == null) {
            request.setAllowInvite((short) 1);
        }
        boolean ok = request.getId() == null ? groupMemberPolicyMapper.insert(request) > 0 : groupMemberPolicyMapper.updateById(request) > 0;
        memberPolicyPublisher.republishAfterCommit(request.getGroupId(), request.getUserId());
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteMemberPolicy(Long id) {
        ImGroupMemberPolicyPo existing = groupMemberPolicyMapper.selectById(id);
        boolean ok = groupMemberPolicyMapper.deleteById(id) > 0;
        if (existing != null) {
            memberPolicyPublisher.republishAfterCommit(existing.getGroupId(), existing.getUserId());
        }
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteMemberPolicies(List<Long> ids) {
        List<ImGroupMemberPolicyPo> existing = groupMemberPolicyMapper.selectBatchIds(ids);
        boolean ok = groupMemberPolicyMapper.deleteBatchIds(ids) > 0;
        existing.forEach(policy -> memberPolicyPublisher.republishAfterCommit(policy.getGroupId(), policy.getUserId()));
        return ok;
    }
}
