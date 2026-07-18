package com.xy.lucky.system.function.group.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public final class GroupAdminVo {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private GroupAdminVo() {
    }

    @Schema(description = "群基础信息")
    public record Group(
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "群主用户ID") Long ownerId,
            @Schema(description = "群类型：1群聊/2聊天室/3频道") Short groupType,
            @Schema(description = "群名称") String groupName,
            @Schema(description = "群头像") String groupAvatar,
            @Schema(description = "群状态：-1已删除/0已封禁/1正常/2已合并") Short groupStatus,
            @Schema(description = "最大成员数") Integer maxMemberCount,
            @Schema(description = "当前成员数") Integer memberCount,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最后消息时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastMessageTime,
            @Schema(description = "最后消息ID") Long lastMessageId,
            @Schema(description = "公告版本号") Long noticeVersion,
            @Schema(description = "群备注") String groupRemark,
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

    @Schema(description = "群扩展配置")
    public record Profile(
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "是否允许发言：1允许/0禁止") Short allowMute,
            @Schema(description = "是否允许发图片：1允许/0禁止") Short allowImage,
            @Schema(description = "是否允许发语音：1允许/0禁止") Short allowVoice,
            @Schema(description = "入群方式") Short joinType,
            @Schema(description = "邀请方式") Short inviteType,
            @Schema(description = "搜索权限") Short searchType,
            @Schema(description = "是否允许@全体成员：1允许/0禁止") Short allowAtAll,
            @Schema(description = "是否允许撤回：1允许/0禁止") Short allowRecall,
            @Schema(description = "撤回时限（秒）") Integer recallTimeoutSec,
            @Schema(description = "是否全员禁言：1是/0否") Short isMuteAll,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "全员禁言截止时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime muteAllUntil,
            @Schema(description = "最大发言限制") Integer maxStatement,
            @Schema(description = "发图等级限制") String allowImageLevel,
            @Schema(description = "发语音等级限制") String allowVoiceLevel,
            @Schema(description = "发言等级限制") String allowMuteLevel,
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

    @Schema(description = "群成员信息")
    public record Member(
            @Schema(description = "主键ID") Long id,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "成员状态：1正常/2已退出/3已踢出/4后台移除/5已封禁") Short memberStatus,
            @Schema(description = "群角色：0普通成员/1群主/2群管理员") Short groupRole,
            @Schema(description = "是否真实成员：1真实/0虚拟") Short isVirtual,
            @Schema(description = "群内昵称") String groupNickname,
            @Schema(description = "群成员头像") String memberProfile,
            @Schema(description = "标识图标") String logoIcon,
            @Schema(description = "标识颜色") String logoColor,
            @Schema(description = "群内备注") String remark,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "入群时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime joinTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "退群/移除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime exitTime,
            @Schema(description = "邀请人ID") Long inviterUserId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "成为群主时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime becameOwnerTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最后发言时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime lastSpeakTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "消息接收起始时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime messageTimeStart,
            @Schema(description = "进群来源") String joinSource,
            @Schema(description = "成员排序值") Long memberSort,
            @Schema(description = "是否群公告置顶") Short groupNoticeTop,
            @Schema(description = "是否允许发言") Short isAllowMute,
            @Schema(description = "是否允许发图片") Short isAllowImage,
            @Schema(description = "是否允许发语音") Short isAllowVoice,
            @Schema(description = "最大发言条数") Integer maxStatement,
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

    @Schema(description = "入群申请")
    public record Request(
            @Schema(description = "主键ID") Long id,
            @Schema(description = "申请单号") Long applyId,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "申请人ID") Long applyUserId,
            @Schema(description = "申请理由") String applyReason,
            @Schema(description = "申请状态：0待处理/1已同意/2已拒绝/3已过期/4已撤销") Short inviteStatus,
            @Schema(description = "处理人ID") Long operatorId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "处理时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime handleTime,
            @Schema(description = "处理备注") String handleRemark,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime expireTime,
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

    @Schema(description = "群公告")
    public record Notice(
            @Schema(description = "公告ID") Long id,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "公告内容") String noticeContent,
            @Schema(description = "是否置顶：1是/0否") Short isTop,
            @Schema(description = "发布人ID") Long publisherId,
            @Schema(description = "公告版本号") Long noticeVersion,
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

    @Schema(description = "群禁言记录")
    public record Forbid(
            @Schema(description = "禁言记录ID") Long id,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "禁言状态") Short forbidStatus,
            @Schema(description = "禁言对象ID") Long forbidId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "禁言时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime forbidTime,
            @Schema(description = "禁言原因") String forbidCause,
            @Schema(description = "解除人ID") Long liftId,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "解除时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime liftTime,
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

    @Schema(description = "群成员变更日志")
    public record MemberLog(
            @Schema(description = "日志ID") Long id,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "变更类型") Short changeType,
            @Schema(description = "变更原因") String changeReason,
            @Schema(description = "操作人ID") Long operatorId,
            @Schema(description = "创建快照") Object createSnapshot,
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

    @Schema(description = "群成员策略")
    public record MemberPolicy(
            @Schema(description = "策略ID") Long id,
            @Schema(description = "群ID") Long groupId,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "是否允许发言") Short allowMute,
            @Schema(description = "是否允许发图片") Short allowImage,
            @Schema(description = "是否允许发语音") Short allowVoice,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "禁言截止时间", type = "string", example = "2026-07-13 10:20:30") LocalDateTime muteUntil,
            @Schema(description = "发言等级") Integer speakLevel,
            @Schema(description = "是否允许@全体成员") Short allowAtAll,
            @Schema(description = "是否允许邀请") Short allowInvite,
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
