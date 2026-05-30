package com.xy.lucky.auth.security.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * OAuth2.1 服务端配置
 *
 * <p>通过 {@code security.oauth2} 前缀绑定，由 {@code ImAuthApplication} 的
 * {@code @EnableConfigurationProperties} 注册为 Spring Bean。
 * 配置授权码有效期、是否强制 PKCE，以及允许的客户端列表（clientId、回调地址、授权范围）。
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.security.oauth2")
public class OAuth2Properties {

    /**
     * 授权码有效期（秒）
     */
    private long authorizationCodeTtlSeconds = 300;

    /**
     * 是否强制 PKCE（默认开启）
     */
    private boolean pkceRequired = true;

    /**
     * 客户端配置列表
     */
    private List<Client> clients = new ArrayList<>();

    @Data
    public static class Client {
        private String clientId;
        private List<String> redirectUris = new ArrayList<>();
        private List<String> scopes = new ArrayList<>();
        private boolean requirePkce = true;
    }
}

