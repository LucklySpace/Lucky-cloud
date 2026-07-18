package com.xy.lucky.system.function.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

public final class ImUserAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private ImUserAdminVo() {
    }

    @Schema(description = "IM 用户基础信息")
    public record User(
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "用户名") String userName,
            @Schema(description = "手机号") String mobile,
            @Schema(description = "邮箱") String email,
            @Schema(description = "用户状态：0禁用/1正常") Short userStatus,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最后登录时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastLoginTime,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }

    @Schema(description = "IM 用户资料")
    public record Profile(
            @Schema(description = "用户ID") Long userId,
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
            @Schema(description = "用户类型：1普通用户/2客服/3机器人") Short userType,
            @Schema(description = "扩展字段") Map<String, Object> userExtra,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }

    @Schema(description = "用户登录令牌")
    public record Token(
            @Schema(description = "令牌ID") Long tokenId,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "设备ID") Long deviceId,
            @Schema(description = "客户端IP") String clientIp,
            @Schema(description = "用户代理") String userAgent,
            @Schema(description = "令牌版本") Long tokenVersion,
            @Schema(description = "令牌族") String tokenFamilyId,
            @Schema(description = "令牌序列号") Integer sequenceNumber,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "颁发时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime issuedAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "访问令牌到期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime accessExpiresAt,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "绝对到期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime absoluteExpiresAt,
            @Schema(description = "是否使用") Boolean isUsed,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "撤销时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime revokedAt,
            @Schema(description = "撤销原因") String revokeReason,
            @Schema(description = "授权类型") String grantType,
            @Schema(description = "授权范围") String scope,
            @Schema(description = "分片键") Long shardKey,
            @Schema(description = "创建者") String creator,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime createTime,
            @Schema(description = "更新者") String updater,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime updateTime,
            @Schema(description = "是否删除") Boolean deleted,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "删除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime deletedTime,
            @Schema(description = "删除人") String deleter,
            @Schema(description = "版本号") Integer version
    ) {
    }
}
