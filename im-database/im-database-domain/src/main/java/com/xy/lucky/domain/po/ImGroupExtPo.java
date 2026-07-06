package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 群扩展配置。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群扩展配置")
@TableName("im_group_ext")
public class ImGroupExtPo extends BasePo {

    /**
     * 群 ID。
     */
    @TableId("group_id")
    private Long groupId;

    /**
     * 是否允许发言。
     */
    @TableField("allow_mute")
    private Short allowMute;

    /**
     * 是否允许发图片。
     */
    @TableField("allow_image")
    private Short allowImage;

    /**
     * 是否允许发语音。
     */
    @TableField("allow_voice")
    private Short allowVoice;

    /**
     * 入群方式。
     */
    @TableField("join_type")
    private Short joinType;

    /**
     * 邀请方式。
     */
    @TableField("invite_type")
    private Short inviteType;

    /**
     * 搜索权限。
     */
    @TableField("search_type")
    private Short searchType;

    /**
     * 是否允许 @ 全体成员。
     */
    @TableField("allow_at_all")
    private Short allowAtAll;

    /**
     * 是否允许撤回。
     */
    @TableField("allow_recall")
    private Short allowRecall;

    /**
     * 撤回时限（秒）。
     */
    @TableField("recall_timeout_sec")
    private Integer recallTimeoutSec;

    /**
     * 是否全员禁言。
     */
    @TableField("is_mute_all")
    private Short isMuteAll;

    /**
     * 全员禁言截止时间。
     */
    @TableField("mute_all_until")
    private LocalDateTime muteAllUntil;

    /**
     * 最大发言限制。
     */
    @TableField("max_statement")
    private Integer maxStatement;

    /**
     * 发图等级限制。
     */
    @TableField("allow_image_level")
    private String allowImageLevel;

    /**
     * 发语音等级限制。
     */
    @TableField("allow_voice_level")
    private String allowVoiceLevel;

    /**
     * 发言等级限制。
     */
    @TableField("allow_mute_level")
    private String allowMuteLevel;
}
