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
@Schema(description = "好友请求信息")
@TableName(value = "im_friend_apply")
public class ImFriendshipRequestPo extends BasePo {

    /**
     * 主键ID
     */
    // int8 雪花代理主键：显式 ASSIGN_ID（否则继承全局 id-type:auto，id 会被排除出 INSERT 落库为 null）
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 申请单号（全局唯一）
     */
    @TableField(value = "apply_id")
    private Long applyId;

    /**
     * 申请人ID
     */
    @TableField(value = "user_id")
    private Long userId;

    /**
     * 被申请人ID
     */
    @TableField(value = "target_id")
    private Long targetId;

    /**
     * 申请理由
     */
    @TableField(value = "apply_reason")
    private String applyReason;

    /**
     * 申请来源（1搜索添加/2手机号/3群聊/4名片/5二维码）
     */
    @TableField(value = "apply_source")
    private Short applySource;

    /**
     * 申请来源ID
     */
    @TableField(value = "apply_source_id")
    private String applySourceId;

    /**
     * 验证类型（1需要验证/2无需验证/3回答问题）
     */
    @TableField(value = "verify_type")
    private Short verifyType;

    /**
     * 验证问题
     */
    @TableField(value = "verify_question")
    private String verifyQuestion;

    /**
     * 验证答案
     */
    @TableField(value = "verify_answer")
    private String verifyAnswer;

    /**
     * 状态（0待处理/1已同意/2已拒绝/3已过期/4已撤销）
     */
    @TableField(value = "apply_status")
    private Short applyStatus;

    /**
     * 处理时间
     */
    @TableField(value = "handle_time")
    private LocalDateTime handleTime;

    /**
     * 处理人ID
     */
    @TableField(value = "handle_id")
    private Long handleId;

    /**
     * 处理备注
     */
    @TableField(value = "handle_remark")
    private String handleRemark;

    /**
     * 过期时间
     */
    @TableField(value = "expire_time")
    private LocalDateTime expireTime;
}
