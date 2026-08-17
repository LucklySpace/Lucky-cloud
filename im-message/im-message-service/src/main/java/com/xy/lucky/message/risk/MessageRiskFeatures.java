package com.xy.lucky.message.risk;

import com.xy.lucky.core.model.IMessage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 仅提取轻量元特征，不把私聊正文传入风控服务。 */
public final class MessageRiskFeatures {

    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)(?:https?://|www\\.)[^\\s]+|(?:[a-z0-9-]+\\.)+(?:com|net|org|cn|io|app)(?:[/\\s]|$)");

    private MessageRiskFeatures() {
    }

    public static Map<String, String> extract(IMessage message, String conversationType, int recipientCount) {
        Map<String, String> features = new LinkedHashMap<>(6);
        features.put("contentType", String.valueOf(message.getMessageContentType()));
        features.put("conversationType", conversationType);
        features.put("recipientCount", String.valueOf(recipientCount));
        if (message.getMessageBody() instanceof IMessage.TextMessageBody body && body.getText() != null) {
            String normalized = normalize(body.getText());
            features.put("contentLength", String.valueOf(normalized.length()));
            features.put("contentHash", fingerprint(normalized));
            features.put("hasUrl", String.valueOf(URL_PATTERN.matcher(normalized).find()));
        }
        return Map.copyOf(features);
    }

    private static String normalize(String value) {
        String source = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(source.length());
        boolean pendingSpace = false;
        for (int index = 0; index < source.length(); index++) {
            char character = source.charAt(index);
            if (Character.isWhitespace(character)) {
                pendingSpace = result.length() > 0;
                continue;
            }
            if (pendingSpace) {
                result.append(' ');
                pendingSpace = false;
            }
            result.append(character);
        }
        return result.toString();
    }

    private static String fingerprint(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("JDK 缺少 SHA-256 算法", exception);
        }
    }
}
