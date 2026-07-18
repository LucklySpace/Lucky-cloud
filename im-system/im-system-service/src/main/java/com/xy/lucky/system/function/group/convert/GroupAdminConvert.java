package com.xy.lucky.system.function.group.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.system.function.group.domain.ImGroupForbidPo;
import com.xy.lucky.system.function.group.domain.ImGroupMemberLogPo;
import com.xy.lucky.system.function.group.domain.ImGroupMemberPolicyPo;
import com.xy.lucky.system.function.group.dto.GroupAdminRequest;
import com.xy.lucky.system.function.group.dto.GroupAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface GroupAdminConvert {

    GroupAdminVo.Group toVo(ImGroupPo source);

    GroupAdminVo.Profile toVo(ImGroupExtPo source);

    GroupAdminVo.Member toVo(ImGroupMemberPo source);

    GroupAdminVo.Request toVo(ImGroupInviteRequestPo source);

    GroupAdminVo.Notice toVo(ImGroupNoticePo source);

    GroupAdminVo.Forbid toVo(ImGroupForbidPo source);

    GroupAdminVo.MemberLog toVo(ImGroupMemberLogPo source);

    GroupAdminVo.MemberPolicy toVo(ImGroupMemberPolicyPo source);

    ImGroupPo toPo(GroupAdminRequest.SaveGroup source);

    ImGroupExtPo toPo(GroupAdminRequest.SaveProfile source);

    ImGroupMemberPo toPo(GroupAdminRequest.SaveMember source);

    ImGroupNoticePo toPo(GroupAdminRequest.SaveNotice source);

    ImGroupForbidPo toPo(GroupAdminRequest.SaveForbid source);

    ImGroupMemberPolicyPo toPo(GroupAdminRequest.SaveMemberPolicy source);

    default Page<GroupAdminVo.Group> toGroupPage(Page<ImGroupPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.Member> toMemberPage(Page<ImGroupMemberPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.Request> toRequestPage(Page<ImGroupInviteRequestPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.Notice> toNoticePage(Page<ImGroupNoticePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.Forbid> toForbidPage(Page<ImGroupForbidPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.MemberLog> toMemberLogPage(Page<ImGroupMemberLogPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<GroupAdminVo.MemberPolicy> toMemberPolicyPage(Page<ImGroupMemberPolicyPo> source) {
        return mapPage(source, this::toVo);
    }

    private static <S, T> Page<T> mapPage(Page<S> source, java.util.function.Function<S, T> converter) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<T> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(converter).toList();
        target.setRecords(records);
        return target;
    }
}
