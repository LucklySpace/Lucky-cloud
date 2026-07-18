package com.xy.lucky.push.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "推送设备分页查询")
public class PushDevicePageQuery {

    @Min(1)
    @Schema(description = "页码", example = "1")
    private long current = 1;

    @Min(1)
    @Max(200)
    @Schema(description = "每页数量", example = "20")
    private long size = 20;

    @Schema(description = "用户 ID")
    private String userId;

    @Schema(description = "设备平台")
    private String platform;

    @Schema(description = "推送通道")
    private String channel;

    @Schema(description = "设备状态，1=启用，0=停用")
    private Short status;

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

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public Short getStatus() {
        return status;
    }

    public void setStatus(Short status) {
        this.status = status;
    }
}
