package com.xy.lucky.platform.config;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "sms")
@Schema(description = "短信配置")
public class SmsProperties {

    @Schema(description = "是否启用短信功能")
    private boolean enabled = false;

    @Schema(description = "默认供应商（原榛子云已停运移除；接入新供应商时以 SmsSender bean 提供实现）")
    private String defaultProvider = "";
}
