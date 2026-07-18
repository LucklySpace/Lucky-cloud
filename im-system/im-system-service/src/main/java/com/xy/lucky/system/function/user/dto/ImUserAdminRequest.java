package com.xy.lucky.system.function.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

public final class ImUserAdminRequest {

    private ImUserAdminRequest() {
    }

    @Schema(description = "创建或更新 IM 用户请求")
    public record SaveUser(
            @Schema(description = "用户ID") Long userId,
            @NotNull @Schema(description = "用户名") String userName,
            @Schema(description = "密码明文，仅创建或重置时传入") String password,
            @Schema(description = "手机号") String mobile,
            @Schema(description = "邮箱") String email,
            @Schema(description = "用户状态：0禁用/1正常") Short userStatus,
            @JsonFormat(pattern = ImUserAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "最后登录时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastLoginTime
    ) {
    }

    @Schema(description = "更新 IM 用户资料请求")
    public record SaveProfile(
            @NotNull @Schema(description = "用户ID") Long userId,
            @Schema(description = "昵称") String nickname,
            @Schema(description = "头像") String avatar,
            @Schema(description = "性别") Short gender,
            @JsonFormat(pattern = "yyyy-MM-dd")
            @Schema(description = "生日", type = "string", example = "2026-07-13") LocalDate birthday,
            @Schema(description = "地址") String location,
            @Schema(description = "个性签名") String selfSignature,
            @Schema(description = "加好友验证类型") Short friendAllowType,
            @Schema(description = "禁用标识") Short isForbidden,
            @Schema(description = "管理员禁止添加好友") Short isAddFriendDisabled,
            @Schema(description = "禁言标识") Short isSilent,
            @Schema(description = "用户类型") Short userType,
            @Schema(description = "扩展字段") Map<String, Object> userExtra
    ) {
    }
}
