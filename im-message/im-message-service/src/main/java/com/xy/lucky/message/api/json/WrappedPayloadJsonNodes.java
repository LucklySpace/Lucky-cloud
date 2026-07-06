package com.xy.lucky.message.api.json;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 兼容 HTTP 请求体：既支持 {@code { "message": {...} }} 包装格式，也支持直接传协议对象。
 */
public final class WrappedPayloadJsonNodes {

    private WrappedPayloadJsonNodes() {
    }

    public static JsonNode unwrap(JsonNode root, String wrappedKey) {
        if (root == null || root.isNull()) {
            return root;
        }
        JsonNode wrapped = root.get(wrappedKey);
        if (wrapped != null && !wrapped.isNull()) {
            return wrapped;
        }
        return root;
    }
}
