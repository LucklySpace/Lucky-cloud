package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.PushResultStatus;

import java.io.Serial;
import java.io.Serializable;

public class PushSendResult implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private PushResultStatus status;
    private String taskId;
    private String detail;

    public static PushSendResult accepted(String taskId) {
        PushSendResult result = new PushSendResult();
        result.setStatus(PushResultStatus.SENT);
        result.setTaskId(taskId);
        result.setDetail("accepted");
        return result;
    }

    public static PushSendResult skipped(String detail) {
        PushSendResult result = new PushSendResult();
        result.setStatus(PushResultStatus.SKIPPED);
        result.setDetail(detail);
        return result;
    }

    public PushResultStatus getStatus() {
        return status;
    }

    public void setStatus(PushResultStatus status) {
        this.status = status;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }
}
