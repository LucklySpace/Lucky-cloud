package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.core.enums.IMStatus;
import com.xy.lucky.core.enums.ImGroupJoinStatus;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    /**
     * 组装「我的群列表」。
     *
     * @param viewerId 查看者——群备注是私有的，只回填此人自己那一份，绝不能带出别人的备注
     */
    public List<GroupSummaryVo> toGroupSummaryVos(List<ImGroupPo> groups, Long viewerId) {
        if (CollectionUtils.isEmpty(groups)) {
            return Collections.emptyList();
        }
        List<ImGroupPo> valid = groups.stream().filter(Objects::nonNull).toList();
        List<Long> groupIds = valid.stream()
                .map(ImGroupPo::getGroupId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        // 两次批量取代替逐群 2N 次（ext + 置顶公告），消灭群列表的 N+1
        Map<Long, ImGroupExtPo> extMap = Optional.ofNullable(groupDomainRepository.listGroupExtByIds(groupIds))
                .orElseGet(Collections::emptyList).stream()
                .filter(e -> e != null && e.getGroupId() != null)
                .collect(Collectors.toMap(ImGroupExtPo::getGroupId, Function.identity(), (a, b) -> a));
        Map<Long, ImGroupNoticePo> topNoticeMap = Optional.ofNullable(groupDomainRepository.listTopGroupNoticesByIds(groupIds))
                .orElseGet(Collections::emptyList).stream()
                .filter(n -> n != null && n.getGroupId() != null)
                .collect(Collectors.toMap(ImGroupNoticePo::getGroupId, Function.identity(), (a, b) -> a));
        List<GroupSummaryVo> summaries = valid.stream()
                .map(g -> {
                    GroupDetailVo detail = applyExtAndNotice(groupMapper.toGroupDetailVo(g),
                            extMap.get(g.getGroupId()), topNoticeMap.get(g.getGroupId()));
                    return groupMapper.toGroupSummaryVo(detail);
                })
                .filter(Objects::nonNull)
                .toList();
        return fillViewerRemarks(summaries, viewerId);
    }

    /** 一次批量取查看者在这些群里的成员行，回填其私有群备注（不做 N 次回源）。 */
    private List<GroupSummaryVo> fillViewerRemarks(List<GroupSummaryVo> summaries, Long viewerId) {
        if (viewerId == null || summaries.isEmpty()) {
            return summaries;
        }
        List<Long> groupIds = summaries.stream()
                .map(GroupSummaryVo::getGroupId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> remarkMap = Optional
                .ofNullable(groupDomainRepository.listMemberRowsOfUser(viewerId, groupIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(m -> m != null && m.getGroupId() != null && m.getRemark() != null)
                .collect(Collectors.toMap(ImGroupMemberPo::getGroupId, ImGroupMemberPo::getRemark, (a, b) -> a));
        if (remarkMap.isEmpty()) {
            return summaries;
        }
        summaries.forEach(vo -> vo.setRemark(remarkMap.get(vo.getGroupId())));
        return summaries;
    }

    /** 单群路径：各查一次 ext + 置顶公告后套用（详情/建群回显等单条场景）。 */
    private GroupDetailVo enrichDetail(GroupDetailVo vo, Long groupId) {
        return applyExtAndNotice(vo, groupDomainRepository.queryGroupExt(groupId),
                groupDomainRepository.queryTopGroupNotice(groupId));
    }

    /** 把群扩展与置顶公告套到详情 VO 上；批量与单群路径共用同一套字段口径。 */
    private GroupDetailVo applyExtAndNotice(GroupDetailVo vo, ImGroupExtPo groupExt, ImGroupNoticePo topNotice) {
        if (groupExt != null) {
            vo.setJoinType(toBusinessJoinType(groupExt.getJoinType()));
            vo.setMuteAll(Objects.equals(groupExt.getIsMuteAll(), (short) 1)
                    ? IMStatus.NO.getCode()
                    : IMStatus.YES.getCode());
        }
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
