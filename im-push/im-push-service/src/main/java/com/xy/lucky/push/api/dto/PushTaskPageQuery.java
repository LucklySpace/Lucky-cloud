package com.xy.lucky.push.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "推送任务分页查询")
public class PushTaskPageQuery {

    @Min(1)
    @Schema(description = "页码", example = "1")
    private long current = 1;

    @Min(1)
    @Max(200)
    @Schema(description = "每页数量", example = "20")
    private long size = 20;

    @Schema(description = "接收用户 ID")
    private String receiverId;

    @Schema(description = "业务消息 ID")
    private String messageId;

    @Schema(description = "任务状态")
    private String status;

    @Schema(description = "推送分类")
    private String category;

    public long getCurrent() {
        return current;
    }

    public void setCurrent(long current) {
        this.current = current;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    public String getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(String receiverId) {
        this.receiverId = receiverId;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }
}
