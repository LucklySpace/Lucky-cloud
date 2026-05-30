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

@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群基础信息")
@TableName(value = "im_group_base")
public class ImGroupPo extends BasePo {

    /**
     * 群组ID
     */
    @TableId(value = "group_id")
    private Long groupId;
    /**
     * 群主用户ID
     */
    @TableField(value = "owner_id")
    private Long ownerId;
    /**
     * 群类型（1群聊/2聊天室/3频道）
     */
    @TableField(value = "group_type")
    private Short groupType;

    /**
     * 群名称
     */
    @TableField(value = "group_name")
    private String groupName;

    /**
     * 群头像
     */
    @TableField(value = "group_avatar")
    private String groupAvatar;

    /**
     * 群状态（-1已删除/0已封禁/1正常/2已合并）
     */
    @TableField(value = "group_status")
    private Short groupStatus;

    /**
     * 最大成员数
     */
    @TableField(value = "max_member_count")
    private Integer maxMemberCount;

    /**
     * 当前成员数
     */
    @TableField(value = "member_count")
    private Integer memberCount;

    /**
     * 最后消息时间
     */
    @TableField(value = "last_message_time")
    private LocalDateTime lastMessageTime;

    /**
     * 最后消息ID
     */
    @TableField(value = "last_message_id")
    private Long lastMessageId;

    /**
     * 公告版本号
     */
    @TableField(value = "notice_version")
    private Long noticeVersion;

    /**
     * 群备注
     */
    @TableField(value = "group_remark")
    private String groupRemark;
}
