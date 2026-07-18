package com.xy.lucky.system.function.push.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lucky.im.push")
public class PushAdminProperties {
    private boolean enabled = false;
    private int tokenTtlDays = 45;
    private long dedupTtlSeconds = 600;
    private int maxAttempts = 3;
    private int retryScanLimit = 200;
    private int dispatchLeaseSeconds = 120;

    private final Provider apns = new Provider();
    private final Provider apnsVoip = new Provider();
    private final Provider fcm = new Provider();
    private final Provider huawei = new Provider();
    private final Provider xiaomi = new Provider();
    private final Provider oppo = new Provider();
    private final Provider vivo = new Provider();
    private final Provider honor = new Provider();
    private final Provider meizu = new Provider();
    private final Provider webPush = new Provider();

    @Getter
    @Setter
    public static class Provider {
        private boolean enabled = false;
        private boolean dryRun = false;
        private String appId;
        private String appKey;
        private String appSecret;
        private String credentialsPath;
        private String credentialsJson;
        private String projectId;
        private String teamId;
        private String keyId;
        private String bundleId;
        private String authKeyPath;
        private String authKeyContent;
        private boolean production = false;
        private String endpoint;
        private String authTokenEndpoint;
        private String topic;
        private String packageName;
        private String region;
        private String sound = "default";
        private String clickAction;
        private String authorization;
        private int connectTimeoutMs = 3000;
        private int readTimeoutMs = 5000;
    }
}
