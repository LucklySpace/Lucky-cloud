package com.xy.lucky.system.function.group.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "群详情")
public record GroupDetailVo(
        @Schema(description = "群基础信息") GroupAdminVo.Group group,
        @Schema(description = "群扩展配置") GroupAdminVo.Profile profile,
        @Schema(description = "群管理员和群主列表") List<GroupAdminVo.Member> managers
) {
}
