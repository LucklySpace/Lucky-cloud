package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Schema(description = "离线推送触发命令")
public class OfflinePushCommand implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotEmpty
    private List<String> receiverIds;

    private String messageId;

    private Integer envelopeCode;

    private PushCategory category = PushCategory.MESSAGE;

    private PushPriority priority = PushPriority.HIGH;

    private String senderId;

    private String sessionId;

    private String title;

    private String body;

    private Integer badge;

    private Boolean silent = false;

    private String collapseKey;

    private Duration ttl = Duration.ofHours(24);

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

    public Integer getBadge() {
        return badge;
    }

    public void setBadge(Integer badge) {
        this.badge = badge;
    }

    public Boolean getSilent() {
        return silent;
    }

    public void setSilent(Boolean silent) {
        this.silent = silent;
    }

    public String getCollapseKey() {
        return collapseKey;
    }

    public void setCollapseKey(String collapseKey) {
        this.collapseKey = collapseKey;
    }

    public Duration getTtl() {
        return ttl;
    }

    public void setTtl(Duration ttl) {
        this.ttl = ttl;
    }

    public Map<String, String> getData() {
        return data;
    }

    public void setData(Map<String, String> data) {
        this.data = data;
    }
}
