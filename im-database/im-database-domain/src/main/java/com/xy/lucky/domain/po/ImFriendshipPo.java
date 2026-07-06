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
@Schema(description = "好友关系信息")
@TableName(value = "im_friend_relation")
public class ImFriendshipPo extends BasePo {

    /**
     * 主键ID
     */
    @TableId(value = "id")
    private Long id;

    /**
     * 用户ID
     */
    @TableField(value = "user_id")
    private Long userId;

    /**
     * 好友用户ID
     */
    @TableField(value = "friend_id")
    private Long friendId;

    /**
     * 关系状态（1正常好友/2已删除/3已拉黑/4已屏蔽）
     */
    @TableField(value = "relation_status")
    private Short relationStatus;

    /**
     * 来源类型（1搜索添加/2手机号/3群聊/4名片/5二维码/6系统推荐）
     */
    @TableField(value = "source_type")
    private Short friendSourceType;

    /**
     * 来源ID（如群ID/名片ID/推荐ID等）
     */
    @TableField(value = "source_id")
    private String sourceId;

    /**
     * 成为好友时间
     */
    @TableField(value = "friend_since_time")
    private LocalDateTime friendSinceTime;

    /**
     * 最近聊天时间
     */
    @TableField(value = "last_chat_time")
    private LocalDateTime lastChatTime;

    /**
     * 已读消息序列
     */
    @TableField(value = "last_read_sequence")
    private Long lastReadSequence;
}
