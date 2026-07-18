package com.xy.lucky.system.function.rbac.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("sys_menu")
public class SysMenuPo {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private String code;
    private String name;
    private String menuType;
    private String permission;
    private String routePath;
    private String icon;
    private String groupCode;
    private String scope;
    private Integer sortOrder;
    private Integer status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer deleted;
}
