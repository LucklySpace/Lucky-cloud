package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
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
    // int8 雪花代理主键：显式 ASSIGN_ID（否则继承全局 id-type:auto，id 会被排除出 INSERT 落库为 null）
    @TableId(value = "id", type = IdType.ASSIGN_ID)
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
     * 好友备注（私有：仅 userId 本人可见，null 表示未设置）。
     *
     * <p>随关系行参与 {@code queryList(userId, minUpdateTimeMs)} 的增量同步，
     * 故备注变更会自然下发到该用户的其它端。清空备注需写入 null——因
     * im-database 全局 {@code field-strategy: NOT_EMPTY} 会跳过 null/""，
     * 必须走 {@code updateRemark} 的显式 set，不能用 {@code modify}。
     */
    @TableField(value = "remark")
    private String remark;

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
