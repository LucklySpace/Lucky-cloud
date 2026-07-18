package com.xy.lucky.system.function.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_push_preference")
public class ImPushPreferencePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String userId;
    private String appCode;
    private Boolean enabled;
    private Boolean showPreview;
    private String quietStart;
    private String quietEnd;
    private String timezone;
    private String mutedSessionIds;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
