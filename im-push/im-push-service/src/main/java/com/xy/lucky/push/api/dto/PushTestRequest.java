package com.xy.lucky.push.api.dto;

import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.Map;

@Schema(description = "推送测试请求")
public class PushTestRequest {

    @NotEmpty
    @Schema(description = "接收用户 ID")
    private List<String> receiverIds;

    @Schema(description = "业务消息 ID")
    private String messageId;

    @Schema(description = "消息信封编码")
    private Integer envelopeCode;

    @Schema(description = "推送分类")
    private PushCategory category = PushCategory.MESSAGE;

    @Schema(description = "推送优先级")
    private PushPriority priority = PushPriority.HIGH;

    @Schema(description = "发送人 ID")
    private String senderId;

    @Schema(description = "会话 ID")
    private String sessionId;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "正文")
    private String body;

    @Schema(description = "透传数据")
    private Map<String, String> data;

    public List<String> getReceiverIds() {
        return receiverIds;
    }

    public void setReceiverIds(List<String> receiverIds) {
        this.receiverIds = receiverIds;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public Integer getEnvelopeCode() {
        return envelopeCode;
    }

    public void setEnvelopeCode(Integer envelopeCode) {
        this.envelopeCode = envelopeCode;
    }

    public PushCategory getCategory() {
        return category;
    }

    public void setCategory(PushCategory category) {
        this.category = category;
    }

    public PushPriority getPriority() {
        return priority;
    }

    public void setPriority(PushPriority priority) {
        this.priority = priority;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public Map<String, String> getData() {
        return data;
    }

    public void setData(Map<String, String> data) {
        this.data = data;
    }
}
