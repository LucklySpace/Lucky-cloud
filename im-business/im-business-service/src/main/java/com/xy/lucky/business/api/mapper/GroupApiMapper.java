package com.xy.lucky.business.api.mapper;

import com.xy.lucky.business.api.dto.group.GroupCommandDto;
import com.xy.lucky.business.api.dto.group.GroupInviteCommandDto;
import com.xy.lucky.business.api.dto.group.GroupMemberCommandDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.group.GroupMemberItemVo;
import com.xy.lucky.business.api.vo.group.GroupMembersMapVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.domain.dto.GroupDto;
import com.xy.lucky.business.domain.dto.GroupInviteDto;
import com.xy.lucky.business.domain.dto.GroupMemberDto;
import com.xy.lucky.business.domain.vo.GroupMemberVo;
import com.xy.lucky.business.domain.vo.GroupVo;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 群组 API 与领域 DTO/VO 的装配器。
 */
@Component
public class GroupApiMapper {

    public GroupDto toGroupDto(GroupCommandDto request) {
        GroupDto dto = new GroupDto();
        BeanUtils.copyProperties(request, dto);
        return dto;
    }

    public GroupInviteDto toGroupInviteDto(GroupInviteCommandDto request) {
        GroupInviteDto dto = new GroupInviteDto();
        BeanUtils.copyProperties(request, dto);
        return dto;
    }

    public GroupMemberDto toGroupMemberDto(GroupMemberCommandDto request) {
        GroupMemberDto dto = new GroupMemberDto();
        BeanUtils.copyProperties(request, dto);
        return dto;
    }

    public GroupTextResultVo toTextResult(String value) {
        return new GroupTextResultVo(value);
    }

    public GroupDetailVo toDetailResponse(GroupVo vo) {
        if (vo == null) {
            return new GroupDetailVo();
        }
        GroupDetailVo r = new GroupDetailVo();
        BeanUtils.copyProperties(vo, r);
        return r;
    }

    public GroupMemberItemVo toMemberItem(GroupMemberVo vo) {
        if (vo == null) {
            return new GroupMemberItemVo();
        }
        GroupMemberItemVo r = new GroupMemberItemVo();
        BeanUtils.copyProperties(vo, r);
        return r;
    }

    public GroupMembersMapVo toMembersMapResponse(Map<?, ?> raw) {
        if (raw == null || raw.isEmpty()) {
            return GroupMembersMapVo.empty();
        }
        Map<Long, GroupMemberItemVo> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : raw.entrySet()) {
            if (e.getKey() instanceof Long key && e.getValue() instanceof GroupMemberVo gv) {
                out.put(key, toMemberItem(gv));
            }
        }
        return new GroupMembersMapVo(out);
    }

    public BooleanResultVo toBooleanResult(Boolean value) {
        return new BooleanResultVo(Boolean.TRUE.equals(value));
    }
}
