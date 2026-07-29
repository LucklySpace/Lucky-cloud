package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群成员信息")
@TableName(value = "im_group_member")
public class ImGroupMemberPo extends BasePo {

    /**
     * 主键ID
     */
    // int8 雪花代理主键：显式 ASSIGN_ID（否则继承全局 id-type:auto，id 会被排除出 INSERT 落库为 null）
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;
    /**
     * 群组ID
     */
    @TableField(value = "group_id")
    private Long groupId;
    /**
     * 成员用户ID
     */
    @TableField(value = "user_id")
    private Long userId;
    /**
     * 成员状态（1正常/2已退出/3已踢出/4后台移除/5已封禁）
     */
    @TableField(value = "member_status")
    private Short memberStatus;

    /**
     * 群角色（0普通成员/1群主/2群管理员）
     */
    @TableField(value = "group_role")
    private Short groupRole;

    /**
     * 是否真实成员（1真实/0虚拟）
     */
    @TableField(value = "is_virtual")
    private Short isVirtual;

    /**
     * 群内昵称（公开：全群可见）
     */
    @TableField(value = "nickname_ingroup")
    private String groupNickname;

    /**
     * 群成员头像
     */
    @TableField(value = "member_profile")
    private String memberProfile;

    /**
     * 标识图标
     */
    @TableField(value = "logo_icon")
    private String logoIcon;

    /**
     * 标识颜色
     */
    @TableField(value = "logo_color")
    private String logoColor;

    /**
     * 群内备注（私有：仅本行 userId 本人可见，null 表示未设置）。
     *
     * <p>与 {@code im_group_base.group_remark} 不是一回事——后者虽也注释为「群备注」，
     * 实为全群共享的群简介（由 GroupDto.introduction 填充、按 introduction 广播）。
     * 此处是每个成员各自一份的私有备注：任何成员都可改自己那份，故只同步本人多端、
     * 不得随成员列表带给他人。
     *
     * <p>清空需写入 null，而 {@code ImGroupMemberService.modify} 走 copyNonNullProperties
     * 合并会跳过 null，故清空必须走 {@code updateMemberProfile} 的显式 set。
     */
    @TableField(value = "remark")
    private String remark;

    /**
     * 入群时间
     */
    @TableField(value = "join_time")
    private LocalDateTime joinTime;

    /**
     * 退群/移除时间
     */
    @TableField(value = "exit_time")
    private LocalDateTime exitTime;

    /**
     * 邀请人ID
     */
    @TableField(value = "inviter_user_id")
    private Long inviterUserId;

    /**
     * 成为群主时间
     */
    @TableField(value = "became_owner_time")
    private LocalDateTime becameOwnerTime;

    /**
     * 最后发言时间
     */
    @TableField(value = "last_speak_time")
    private LocalDateTime lastSpeakTime;

    /**
     * 消息接收起始时间
     */
    @TableField(value = "msg_time_start")
    private LocalDateTime messageTimeStart;

    /**
     * 进群来源
     */
    @TableField(value = "join_source")
    private String joinSource;

    /**
     * 成员排序值
     */
    @TableField(value = "member_sort")
    private Long memberSort;

    /**
     * 是否群公告置顶
     */
    @TableField(value = "group_notice_top")
    private Short groupNoticeTop;

    /**
     * 是否允许发言
     */
    @TableField(value = "is_allow_mute")
    private Short isAllowMute;

    /**
     * 是否允许发图片
     */
    @TableField(value = "is_allow_image")
    private Short isAllowImage;

    /**
     * 是否允许发语音
     */
    @TableField(value = "is_allow_voice")
    private Short isAllowVoice;

    /**
     * 最大发言条数
     */
    @TableField(value = "max_statement")
    private Integer maxStatement;

}
