package com.xy.lucky.system.framework.auth;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class AdminPasswordHashService {

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);

    public String encode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        return bcrypt.encode(raw);
    }

    /** 支持旧 SHA-256 哈希平滑迁移，成功登录后由控制器升级为 BCrypt。 */
    public boolean matches(String raw, String stored) {
        if (raw == null || stored == null || stored.isBlank()) {
            return false;
        }
        if (isLegacy(stored)) {
            return MessageDigest.isEqual(sha256(raw).getBytes(StandardCharsets.US_ASCII),
                    stored.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
        }
        String normalized = stored.startsWith("{bcrypt}") ? stored.substring("{bcrypt}".length()) : stored;
        try {
            return bcrypt.matches(raw, normalized);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public boolean isLegacy(String stored) {
        return stored != null && stored.matches("(?i)[0-9a-f]{64}");
    }

    public String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(String.valueOf(raw).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
