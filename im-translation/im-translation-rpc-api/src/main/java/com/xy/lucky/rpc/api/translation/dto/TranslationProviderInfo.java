package com.xy.lucky.rpc.api.translation.dto;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;

import java.io.Serial;
import java.io.Serializable;

public class TranslationProviderInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private TranslationProviderType provider;
    private String providerCode;
    private boolean enabled;
    private String modelName;
    private String endpoint;

    public TranslationProviderInfo() {
    }

    public TranslationProviderInfo(TranslationProviderType provider, boolean enabled, String modelName, String endpoint) {
        this.provider = provider;
        this.enabled = enabled;
        this.modelName = modelName;
        this.endpoint = endpoint;
    }

    public TranslationProviderInfo(TranslationProviderType provider, String providerCode, boolean enabled,
                                   String modelName, String endpoint) {
        this.provider = provider;
        this.providerCode = providerCode;
        this.enabled = enabled;
        this.modelName = modelName;
        this.endpoint = endpoint;
    }

    public TranslationProviderType getProvider() {
        return provider;
    }

    public void setProvider(TranslationProviderType provider) {
        this.provider = provider;
    }

    public String getProviderCode() {
        return providerCode;
    }

    public void setProviderCode(String providerCode) {
        this.providerCode = providerCode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }
}
