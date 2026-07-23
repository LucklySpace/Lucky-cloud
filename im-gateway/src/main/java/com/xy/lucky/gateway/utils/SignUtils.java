package com.xy.lucky.gateway.utils;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class SignUtils {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private SignUtils() {
    }

    /**
     * 计算签名：仅兼容原有标量参数规范；带复杂参数的请求由过滤器拒绝，不能静默绕过完整性校验。
     */
    public static String calculateSign(Map<String, ?> params, String appSecret) {
        SortedMap<String, String> sortedParams = new TreeMap<>();
        if (params != null) {
            for (Map.Entry<String, ?> entry : params.entrySet()) {
                String key = entry.getKey();
                if ("sign".equalsIgnoreCase(key)) {
                    continue;
                }

                Object value = entry.getValue();
                if (value instanceof String || value instanceof Number || value instanceof Boolean) {
                    sortedParams.put(key, String.valueOf(value));
                }
            }
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            sb.append(entry.getKey()).append("=").append(entry.getValue()).append("&");
        }
        if (!sb.isEmpty()) {
            sb.setLength(sb.length() - 1);
        }
        return hmacSha256Hex(sb.toString(), appSecret == null ? "" : appSecret);
    }


    private static String hmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02X", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("calculate gateway sign failed", e);
        }
    }
}
