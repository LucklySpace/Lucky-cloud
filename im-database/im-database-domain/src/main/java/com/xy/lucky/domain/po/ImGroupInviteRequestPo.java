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
@Schema(description = "群申请记录")
@TableName(value = "im_group_apply")
public class ImGroupInviteRequestPo extends BasePo {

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
     * 群ID
     */
    @TableField(value = "group_id")
    private Long groupId;

    /**
     * 申请人ID
     */
    @TableField(value = "apply_user_id")
    private Long applyUserId;

    /**
     * 申请理由
     */
    @TableField(value = "apply_reason")
    private String applyReason;

    /**
     * 状态（0待处理/1已同意/2已拒绝/3已过期/4已撤销）
     */
    @TableField(value = "invite_status")
    private Short inviteStatus;

    /**
     * 处理人ID
     */
    @TableField(value = "operator_id")
    private Long operatorId;

    /**
     * 处理时间
     */
    @TableField(value = "handle_time")
    private LocalDateTime handleTime;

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
