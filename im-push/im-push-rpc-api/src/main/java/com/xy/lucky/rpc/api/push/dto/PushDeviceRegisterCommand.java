package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushPlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.Map;

@Schema(description = "设备推送 Token 注册命令")
public class PushDeviceRegisterCommand implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotBlank
    @Schema(description = "用户 ID")
    private String userId;

    @NotBlank
    @Schema(description = "客户端设备 ID")
    private String deviceId;

    @NotNull
    @Schema(description = "设备平台")
    private PushPlatform platform;

    @NotNull
    @Schema(description = "推送通道")
    private PushChannel channel;

    @NotBlank
    @Schema(description = "厂商推送 Token")
    private String token;

    @Schema(description = "应用编码")
    private String appCode;

    @Schema(description = "包名 / Bundle ID")
    private String packageName;

    @Schema(description = "设备名称")
    private String deviceName;

    @Schema(description = "设备型号")
    private String deviceModel;

    @Schema(description = "系统版本")
    private String osVersion;

    @Schema(description = "App 版本")
    private String appVersion;

    @Schema(description = "语言，如 zh-CN")
    private String language;

    @Schema(description = "时区，如 Asia/Shanghai")
    private String timezone;

    @Schema(description = "是否允许通知")
    private Boolean notificationEnabled;

    @Schema(description = "客户端刷新时间")
    private OffsetDateTime refreshedAt;

    @Schema(description = "扩展信息")
    private Map<String, String> metadata;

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

    public PushPlatform getPlatform() {
        return platform;
    }

    public void setPlatform(PushPlatform platform) {
        this.platform = platform;
    }

    public PushChannel getChannel() {
        return channel;
    }

    public void setChannel(PushChannel channel) {
        this.channel = channel;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getAppCode() {
        return appCode;
    }

    public void setAppCode(String appCode) {
        this.appCode = appCode;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    public String getDeviceModel() {
        return deviceModel;
    }

    public void setDeviceModel(String deviceModel) {
        this.deviceModel = deviceModel;
    }

    public String getOsVersion() {
        return osVersion;
    }

    public void setOsVersion(String osVersion) {
        this.osVersion = osVersion;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public void setAppVersion(String appVersion) {
        this.appVersion = appVersion;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public Boolean getNotificationEnabled() {
        return notificationEnabled;
    }

    public void setNotificationEnabled(Boolean notificationEnabled) {
        this.notificationEnabled = notificationEnabled;
    }

    public OffsetDateTime getRefreshedAt() {
        return refreshedAt;
    }

    public void setRefreshedAt(OffsetDateTime refreshedAt) {
        this.refreshedAt = refreshedAt;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }
}
