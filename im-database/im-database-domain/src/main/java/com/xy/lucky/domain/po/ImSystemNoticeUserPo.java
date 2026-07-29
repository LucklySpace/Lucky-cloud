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
@Schema(description = "系统通知-用户已读状态")
@TableName(value = "im_system_notice_user")
public class ImSystemNoticeUserPo extends BasePo {

    // int8 雪花代理主键：显式 ASSIGN_ID（否则继承全局 id-type:auto，id 会被排除出 INSERT 落库为 null）
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField(value = "notice_id")
    private Long noticeId;

    @TableField(value = "user_id")
    private Long userId;

    @TableField(value = "read_status")
    private Short readStatus;

    @TableField(value = "read_time")
    private LocalDateTime readTime;
}

