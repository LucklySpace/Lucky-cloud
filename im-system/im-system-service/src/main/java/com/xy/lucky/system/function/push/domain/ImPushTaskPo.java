package com.xy.lucky.system.function.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_push_task")
public class ImPushTaskPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String taskId;
    private String messageId;
    private Integer envelopeCode;
    private String category;
    private String priority;
    private String senderId;
    private String receiverId;
    private String sessionId;
    private String title;
    private String body;
    private Integer badge;
    private Boolean silent;
    private String collapseKey;
    private Integer ttlSeconds;
    private String dataJson;
    private String status;
    private Integer attemptCount;
    private LocalDateTime nextRetryTime;
    private LocalDateTime sentTime;
    private String failReason;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
