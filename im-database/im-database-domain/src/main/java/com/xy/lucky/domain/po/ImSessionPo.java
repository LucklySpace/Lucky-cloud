package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "会话主表（单聊/群聊统一承载）")
@TableName(value = "im_session")
public class ImSessionPo extends BasePo {

    @TableId(value = "session_id")
    private Long sessionId;

    @TableField(value = "session_type")
    private Short sessionType;

    @TableField(value = "user_a_id")
    private Long userAId;

    @TableField(value = "user_b_id")
    private Long userBId;

    @TableField(value = "group_id")
    private Long groupId;

    @TableField(value = "session_status")
    private Short sessionStatus;
}

