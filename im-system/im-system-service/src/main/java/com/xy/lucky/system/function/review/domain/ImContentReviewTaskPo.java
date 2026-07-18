package com.xy.lucky.system.function.review.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("im_content_review_task")
public class ImContentReviewTaskPo {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Short reviewType;
    private Short contentType;
    private String bizType;
    private Long targetId;
    private Long userId;
    private String contentSummary;
    private String mediaUrl;
    private Short riskLevel;
    private Short reviewStatus;
    private Short actionType;
    private String aiResult;
    private Long reviewerId;
    private LocalDateTime reviewedAt;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleted;
}
