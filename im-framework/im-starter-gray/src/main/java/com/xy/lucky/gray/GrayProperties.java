package com.xy.lucky.gray;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties("lucky.im.gray")
public class GrayProperties {

    private boolean enabled;
    private String version = "gray";
    private String routeHeader = "X-Gray";
    private String tagHeader = "X-Gray-Tag";
    private String userHeader = "X-User-Id";
    private String userAttribute = "userId";
    private String userParameter = "uid";
    private String metadataKey = "gray-version";
    private int percentage;
    private boolean fallbackToStable = true;
    private List<String> userWhitelist = new ArrayList<>();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getRouteHeader() { return routeHeader; }
    public void setRouteHeader(String routeHeader) { this.routeHeader = routeHeader; }
    public String getTagHeader() { return tagHeader; }
    public void setTagHeader(String tagHeader) { this.tagHeader = tagHeader; }
    public String getUserHeader() { return userHeader; }
    public void setUserHeader(String userHeader) { this.userHeader = userHeader; }
    public String getUserAttribute() { return userAttribute; }
    public void setUserAttribute(String userAttribute) { this.userAttribute = userAttribute; }
    public String getUserParameter() { return userParameter; }
    public void setUserParameter(String userParameter) { this.userParameter = userParameter; }
    public String getMetadataKey() { return metadataKey; }
    public void setMetadataKey(String metadataKey) { this.metadataKey = metadataKey; }
    public int getPercentage() { return percentage; }
    public void setPercentage(int percentage) { this.percentage = percentage; }
    public boolean isFallbackToStable() { return fallbackToStable; }
    public void setFallbackToStable(boolean fallbackToStable) { this.fallbackToStable = fallbackToStable; }
    public List<String> getUserWhitelist() { return userWhitelist; }
    public void setUserWhitelist(List<String> userWhitelist) {
        this.userWhitelist = userWhitelist == null ? new ArrayList<>() : new ArrayList<>(userWhitelist);
    }
}
