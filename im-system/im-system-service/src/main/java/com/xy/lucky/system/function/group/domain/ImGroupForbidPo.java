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
@TableName("im_group_forbid")
public class ImGroupForbidPo extends BasePo {

    @TableId("id")
    private Long id;

    @TableField("group_id")
    private Long groupId;

    @TableField("forbid_status")
    private Short forbidStatus;

    @TableField("forbid_id")
    private Long forbidId;

    @TableField("forbid_time")
    private LocalDateTime forbidTime;

    @TableField("forbid_cause")
    private String forbidCause;

    @TableField("lift_id")
    private Long liftId;

    @TableField("lift_time")
    private LocalDateTime liftTime;
}
