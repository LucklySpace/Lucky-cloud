package com.xy.lucky.auth.security.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 认证请求上下文
 *
 * <p>封装 HTTP 请求中与客户端身份相关的元数据，在认证过滤器中提取后
 * 传递给各认证 Provider，用于限流和验证码绑定校验。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthRequestContext {

    /**
     * 客户端 IP 地址（从 X-Forwarded-For / RemoteAddr 解析）
     */
    private String clientIp;

    /** 设备唯一标识（从请求头 X-Device-Id 或 IP 摘要派生） */
    private String deviceId;
}

