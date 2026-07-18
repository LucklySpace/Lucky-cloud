package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.PushChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import java.io.Serial;
import java.io.Serializable;

@Schema(description = "设备推送 Token 注销命令")
public class PushDeviceUnregisterCommand implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotBlank
    private String userId;

    @NotBlank
    private String deviceId;

    private PushChannel channel;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public PushChannel getChannel() {
        return channel;
    }

    public void setChannel(PushChannel channel) {
        this.channel = channel;
    }
}
