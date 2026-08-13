package com.xy.lucky.system.function.organization.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("sys_user_post")
public class SysUserPostPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long postId;
    private OffsetDateTime createdAt;
    private Long createdBy;
}
