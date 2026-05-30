package com.xy.lucky.business.api.vo.group;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群成员映射（userId -> 成员信息）")
public class GroupMembersMapVo implements Serializable {

    @Schema(description = "成员映射")
    private Map<Long, GroupMemberItemVo> members;

    public static GroupMembersMapVo empty() {
        return new GroupMembersMapVo(new LinkedHashMap<>());
    }
}
