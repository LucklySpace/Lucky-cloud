package com.xy.lucky.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_push_attempt")
public class PushAttemptPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String taskId;
    private Long deviceId;
    private String userId;
    private String channel;
    private String providerMessageId;
    private String status;
    private String errorCode;
    private String errorMessage;
    private Long costMs;
    private LocalDateTime createTime;
}
