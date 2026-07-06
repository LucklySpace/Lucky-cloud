package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.core.enums.IMStatus;
import com.xy.lucky.core.enums.ImGroupJoinStatus;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 群视图聚合：经 {@link GroupDomainRepository} 拉取扩展/公告，避免重复 Dubbo 字段注入。
 */
@Component
@RequiredArgsConstructor
public class GroupViewAssembler {

    private final GroupMapper groupMapper;
    private final GroupDomainRepository groupDomainRepository;

    public GroupDetailVo toGroupDetailVo(ImGroupPo group) {
        if (group == null) {
            return new GroupDetailVo();
        }
        return enrichDetail(groupMapper.toGroupDetailVo(group), group.getGroupId());
    }

    public GroupSummaryVo toGroupSummaryVo(ImGroupPo group) {
        if (group == null) {
            return null;
        }
        GroupDetailVo detail = enrichDetail(groupMapper.toGroupDetailVo(group), group.getGroupId());
        return groupMapper.toGroupSummaryVo(detail);
    }

    public List<GroupSummaryVo> toGroupSummaryVos(List<ImGroupPo> groups) {
        if (CollectionUtils.isEmpty(groups)) {
            return Collections.emptyList();
        }
        return groups.stream()
                .filter(Objects::nonNull)
                .map(this::toGroupSummaryVo)
                .filter(Objects::nonNull)
                .toList();
    }

    private GroupDetailVo enrichDetail(GroupDetailVo vo, Long groupId) {
        ImGroupExtPo groupExt = groupDomainRepository.queryGroupExt(groupId);
        if (groupExt != null) {
            vo.setJoinType(toBusinessJoinType(groupExt.getJoinType()));
            vo.setMuteAll(Objects.equals(groupExt.getIsMuteAll(), (short) 1)
                    ? IMStatus.NO.getCode()
                    : IMStatus.YES.getCode());
        }
        ImGroupNoticePo topNotice = groupDomainRepository.queryTopGroupNotice(groupId);
        if (topNotice != null) {
            vo.setNotification(topNotice.getNoticeContent());
        }
        return vo;
    }

    public static Integer toBusinessJoinType(Short schemaJoinType) {
        if (schemaJoinType == null) {
            return ImGroupJoinStatus.FREE.getCode();
        }
        return switch (schemaJoinType) {
            case 2 -> ImGroupJoinStatus.APPROVE.getCode();
            case 3 -> ImGroupJoinStatus.BAN.getCode();
            default -> ImGroupJoinStatus.FREE.getCode();
        };
    }

    /**
     * 业务层入群方式转为 schema 编码。
     */
    public static Short toSchemaJoinType(Integer businessJoinType) {
        if (businessJoinType == null) {
            return (short) 1;
        }
        return switch (businessJoinType) {
            case 1 -> (short) 2;
            case 0 -> (short) 3;
            default -> (short) 1;
        };
    }
}
