package com.xy.lucky.system.function.group.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class GroupAdminRequest {

    private GroupAdminRequest() {
    }

    @Schema(description = "创建或更新群基础信息请求")
    public record SaveGroup(
            @Schema(description = "群ID，创建时可为空") Long groupId,
            @NotNull @Schema(description = "群主用户ID") Long ownerId,
            @Schema(description = "群类型：1群聊/2聊天室/3频道") Short groupType,
            @NotNull @Schema(description = "群名称") String groupName,
            @Schema(description = "群头像") String groupAvatar,
            @Schema(description = "群状态：-1已删除/0已封禁/1正常/2已合并") Short groupStatus,
            @Schema(description = "最大成员数") Integer maxMemberCount,
            @Schema(description = "当前成员数") Integer memberCount,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "最后消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastMessageTime,
            @Schema(description = "最后消息ID") Long lastMessageId,
            @Schema(description = "公告版本号") Long noticeVersion,
            @Schema(description = "群备注") String groupRemark
    ) {
    }

    @Schema(description = "更新群扩展配置请求")
    public record SaveProfile(
            @NotNull @Schema(description = "群ID") Long groupId,
            @Schema(description = "是否允许发言：1允许/0禁止") Short allowMute,
            @Schema(description = "是否允许发图片：1允许/0禁止") Short allowImage,
            @Schema(description = "是否允许发语音：1允许/0禁止") Short allowVoice,
            @Schema(description = "入群方式") Short joinType,
            @Schema(description = "邀请方式") Short inviteType,
            @Schema(description = "搜索权限") Short searchType,
            @Schema(description = "是否允许@全体成员") Short allowAtAll,
            @Schema(description = "是否允许撤回") Short allowRecall,
            @Schema(description = "撤回时限（秒）") Integer recallTimeoutSec,
            @Schema(description = "是否全员禁言") Short isMuteAll,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "全员禁言截止时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime muteAllUntil,
            @Schema(description = "最大发言限制") Integer maxStatement,
            @Schema(description = "发图等级限制") String allowImageLevel,
            @Schema(description = "发语音等级限制") String allowVoiceLevel,
            @Schema(description = "发言等级限制") String allowMuteLevel
    ) {
    }

    @Schema(description = "新增或更新群成员请求")
    public record SaveMember(
            @Schema(description = "主键ID") Long id,
            @NotNull @Schema(description = "群ID") Long groupId,
            @NotNull @Schema(description = "用户ID") Long userId,
            @Schema(description = "成员状态：1正常/2已退出/3已踢出/4后台移除/5已封禁") Short memberStatus,
            @Schema(description = "群角色：0普通成员/1群主/2群管理员") Short groupRole,
            @Schema(description = "是否真实成员") Short isVirtual,
            @Schema(description = "群内昵称") String groupNickname,
            @Schema(description = "群成员头像") String memberProfile,
            @Schema(description = "群内备注") String remark,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "入群时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime joinTime,
            @Schema(description = "邀请人ID") Long inviterUserId,
            @Schema(description = "进群来源") String joinSource
    ) {
    }

    @Schema(description = "创建或更新群公告请求")
    public record SaveNotice(
            @Schema(description = "公告ID") Long id,
            @NotNull @Schema(description = "群ID") Long groupId,
            @NotNull @Schema(description = "公告内容") String noticeContent,
            @Schema(description = "是否置顶") Short isTop,
            @Schema(description = "发布人ID") Long publisherId,
            @Schema(description = "公告版本号") Long noticeVersion
    ) {
    }

    @Schema(description = "新增或更新群禁言记录请求")
    public record SaveForbid(
            @Schema(description = "禁言记录ID") Long id,
            @NotNull @Schema(description = "群ID") Long groupId,
            @Schema(description = "禁言状态") Short forbidStatus,
            @NotNull @Schema(description = "禁言对象ID") Long forbidId,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "禁言时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime forbidTime,
            @Schema(description = "禁言原因") String forbidCause,
            @Schema(description = "解除人ID") Long liftId,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "解除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime liftTime
    ) {
    }

    @Schema(description = "新增或更新群成员策略请求")
    public record SaveMemberPolicy(
            @Schema(description = "策略ID") Long id,
            @NotNull @Schema(description = "群ID") Long groupId,
            @NotNull @Schema(description = "用户ID") Long userId,
            @Schema(description = "是否允许发言") Short allowMute,
            @Schema(description = "是否允许发图片") Short allowImage,
            @Schema(description = "是否允许发语音") Short allowVoice,
            @JsonFormat(pattern = GroupAdminVo.DATE_TIME_PATTERN)
            @Schema(description = "禁言截止时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime muteUntil,
            @Schema(description = "发言等级") Integer speakLevel,
            @Schema(description = "是否允许@全体成员") Short allowAtAll,
            @Schema(description = "是否允许邀请") Short allowInvite
    ) {
    }

    @Schema(description = "批量删除群治理记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
