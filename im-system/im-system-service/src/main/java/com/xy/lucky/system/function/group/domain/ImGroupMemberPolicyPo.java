package com.xy.lucky.system.function.group.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("im_group_member_policy")
public class ImGroupMemberPolicyPo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("group_id")
    private Long groupId;

    @TableField("user_id")
    private Long userId;

    @TableField("allow_mute")
    private Short allowMute;

    @TableField("allow_image")
    private Short allowImage;

    @TableField("allow_voice")
    private Short allowVoice;

    @TableField("mute_until")
    private LocalDateTime muteUntil;

    @TableField("speak_level")
    private Integer speakLevel;

    @TableField("allow_at_all")
    private Short allowAtAll;

    @TableField("allow_invite")
    private Short allowInvite;
}
