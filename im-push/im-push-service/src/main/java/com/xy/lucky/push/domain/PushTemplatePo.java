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
    /** 渠道：PUSH/SMS/EMAIL/INBOX；存量为 PUSH。 */
    private String channel;
    private String category;
    private String locale;
    /** 标题/主题（EMAIL=主题、PUSH/INBOX=标题、SMS 忽略）。 */
    private String titleTemplate;
    private String bodyTemplate;
    /** 正文类型：TEXT/HTML（EMAIL 用）。 */
    private String contentType;
    /** 声明的占位符清单（JSON 数组），供后台校验/提示。 */
    private String variables;
    private Boolean previewSensitive;
    private Short status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
