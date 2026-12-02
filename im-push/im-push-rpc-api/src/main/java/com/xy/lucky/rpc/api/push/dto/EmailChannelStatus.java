package com.xy.lucky.rpc.api.push.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * EMAIL 渠道在 im-push 上的<b>生效</b>状态（yml + im_config 覆盖合并后），不含密码。
 */
@Schema(description = "EMAIL 渠道生效状态")
public class EmailChannelStatus implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "渠道总开关")
    private boolean enabled;

    @Schema(description = "渠道是否可用（开关开 + host/from 齐全）")
    private boolean ready;

    private String host;
    private Integer port;
    private boolean ssl;
    private String from;

    @Schema(description = "SMTP 用户名（展示用，不是密码）")
    private String username;

    @Schema(description = "是否已配置密码")
    private boolean passwordSet;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isReady() {
        return ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public boolean isSsl() {
        return ssl;
    }

    public void setSsl(boolean ssl) {
        this.ssl = ssl;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public boolean isPasswordSet() {
        return passwordSet;
    }

    public void setPasswordSet(boolean passwordSet) {
        this.passwordSet = passwordSet;
    }
}
