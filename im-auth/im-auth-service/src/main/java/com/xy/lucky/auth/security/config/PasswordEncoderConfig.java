package com.xy.lucky.auth.security.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.scrypt.SCryptPasswordEncoder;

import java.util.HashMap;
import java.util.Map;

/**
 * 密码编码器配置
 *
 * <p>使用 {@link DelegatingPasswordEncoder} 支持多种算法并行，
 * 以便在不强制迁移旧密码的前提下平滑升级加密算法。
 *
 * <ul>
 *   <li>默认算法由配置项 {@code password.encode.key} 指定（默认 {@code bcrypt}）</li>
 *   <li>已有不带前缀的旧密码，回退到 BCrypt 匹配（向后兼容）</li>
 * </ul>
 */
@Configuration
public class PasswordEncoderConfig {

    private static final int SCRYPT_CPU_COST = 4;
    private static final int SCRYPT_MEMORY_COST = 8;
    private static final int SCRYPT_PARALLELIZATION = 1;
    private static final int SCRYPT_KEY_LENGTH = 32;
    private static final int SCRYPT_SALT_LENGTH = 16;

    /**
     * 默认编码算法 key，对应 encoders 中的注册名
     */
    @Value("${password.encode.key:bcrypt}")
    private String passwordEncodeKey;

    /**
     * 构建支持多算法的密码编码器
     *
     * <p>支持的算法：
     * <ul>
     *   <li>{@code bcrypt}  - BCrypt（默认）</li>
     *   <li>{@code pbkdf2}  - PBKDF2</li>
     *   <li>{@code scrypt}  - SCrypt</li>
     * </ul>
     *
     * @return 配置好的 PasswordEncoder
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put("bcrypt", new BCryptPasswordEncoder());
        encoders.put("pbkdf2", Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8());
        encoders.put("scrypt", new SCryptPasswordEncoder(SCRYPT_CPU_COST, SCRYPT_MEMORY_COST, SCRYPT_PARALLELIZATION, SCRYPT_KEY_LENGTH, SCRYPT_SALT_LENGTH));

        DelegatingPasswordEncoder delegating = new DelegatingPasswordEncoder(passwordEncodeKey, encoders);
        // 兼容历史遗留的无前缀 BCrypt 密码，避免迁移时验证失败
        delegating.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
        return delegating;
    }
}
