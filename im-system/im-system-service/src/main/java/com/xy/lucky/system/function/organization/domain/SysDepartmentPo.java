package com.xy.lucky.system.function.organization.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("sys_department")
public class SysDepartmentPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private String code;
    private String name;
    private Long leaderUserId;
    private String phone;
    private String email;
    private Integer sortOrder;
    private Integer status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer deleted;
}
