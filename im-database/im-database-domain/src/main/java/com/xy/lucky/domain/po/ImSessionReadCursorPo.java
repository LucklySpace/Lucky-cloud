package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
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
@Schema(description = "会话已读游标")
@TableName(value = "im_session_read_cursor")
public class ImSessionReadCursorPo extends BasePo {

    // int8 雪花代理主键（非 bigserial，DB 不自增）：必须显式 ASSIGN_ID 让 MP 生成雪花，
    // 否则继承全局 id-type:auto 会把 id 排除出 INSERT，落库为 null 触发 not-null 约束。
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField(value = "owner_id")
    private Long ownerId;

    @TableField(value = "session_id")
    private Long sessionId;

    @TableField(value = "read_seq")
    private Long readSeq;

    @TableField(value = "last_read_time")
    private LocalDateTime lastReadTime;
}
