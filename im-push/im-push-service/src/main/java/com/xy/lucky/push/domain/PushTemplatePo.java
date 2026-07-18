package com.xy.lucky.push.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_push_template")
public class PushTemplatePo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String templateCode;
    private String category;
    private String locale;
    private String titleTemplate;
    private String bodyTemplate;
    private Boolean previewSensitive;
    private Short status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
