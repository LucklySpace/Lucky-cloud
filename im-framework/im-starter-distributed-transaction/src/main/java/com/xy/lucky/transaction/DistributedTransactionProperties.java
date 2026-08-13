package com.xy.lucky.transaction;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("lucky.im.transaction")
public class DistributedTransactionProperties {

    private Duration timeout = Duration.ofSeconds(60);
    private String namePrefix = "lucky-im";

    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration timeout) { this.timeout = timeout; }
    public String getNamePrefix() { return namePrefix; }
    public void setNamePrefix(String namePrefix) { this.namePrefix = namePrefix; }
}
