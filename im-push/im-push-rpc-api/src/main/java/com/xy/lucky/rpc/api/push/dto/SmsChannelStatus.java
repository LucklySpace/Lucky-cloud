package com.xy.lucky.rpc.api.push.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * SMS 渠道在 im-push 上的<b>生效</b>状态（yml + im_config 覆盖合并后），不含凭证。
 */
@Schema(description = "SMS 渠道生效状态")
public class SmsChannelStatus implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "渠道总开关（lucky.im.notify.sms.enabled）")
    private boolean enabled;

    @Schema(description = "默认国家码")
    private String defaultCountryCode;

    @Schema(description = "国内泳道服务商链（按序故障转移）")
    private List<String> domesticRoute = new ArrayList<>();

    @Schema(description = "国际泳道服务商链")
    private List<String> internationalRoute = new ArrayList<>();

    @Schema(description = "已注册服务商及其凭证是否齐全")
    private List<Provider> providers = new ArrayList<>();

    @Schema(description = "outbox 积压（已受理未投出）；-1 表示读取失败")
    private long outboxPending;

    @Schema(description = "服务商状态")
    public static class Provider implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        private String name;
        private boolean configured;

        public Provider() {
        }

        public Provider(String name, boolean configured) {
            this.name = name;
            this.configured = configured;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public boolean isConfigured() {
            return configured;
        }

        public void setConfigured(boolean configured) {
            this.configured = configured;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDefaultCountryCode() {
        return defaultCountryCode;
    }

    public void setDefaultCountryCode(String defaultCountryCode) {
        this.defaultCountryCode = defaultCountryCode;
    }

    public List<String> getDomesticRoute() {
        return domesticRoute;
    }

    public void setDomesticRoute(List<String> domesticRoute) {
        this.domesticRoute = domesticRoute;
    }

    public List<String> getInternationalRoute() {
        return internationalRoute;
    }

    public void setInternationalRoute(List<String> internationalRoute) {
        this.internationalRoute = internationalRoute;
    }

    public List<Provider> getProviders() {
        return providers;
    }

    public void setProviders(List<Provider> providers) {
        this.providers = providers;
    }

    public long getOutboxPending() {
        return outboxPending;
    }

    public void setOutboxPending(long outboxPending) {
        this.outboxPending = outboxPending;
    }
}
