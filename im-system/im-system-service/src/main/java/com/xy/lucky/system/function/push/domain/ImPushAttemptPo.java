package com.xy.lucky.system.function.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_push_attempt")
public class ImPushAttemptPo {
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
