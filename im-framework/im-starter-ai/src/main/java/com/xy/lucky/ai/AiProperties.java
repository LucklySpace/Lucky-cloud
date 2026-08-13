package com.xy.lucky.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lucky.im.ai")
public class AiProperties {

    private boolean enabled = true;
    private String systemPrompt = "You are a concise and reliable assistant.";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }
}
