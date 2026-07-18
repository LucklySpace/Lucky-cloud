package com.xy.lucky.system.function.group.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.xy.lucky.domain.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName(value = "im_group_member_log", autoResultMap = true)
public class ImGroupMemberLogPo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("group_id")
    private Long groupId;

    @TableField("user_id")
    private Long userId;

    @TableField("change_type")
    private Short changeType;

    @TableField("change_reason")
    private String changeReason;

    @TableField("operator_id")
    private Long operatorId;

    @TableField(value = "create_snapshot", typeHandler = JacksonTypeHandler.class)
    private Object createSnapshot;
}
