package com.xy.lucky.auth.security.policy;

import com.xy.lucky.auth.service.AuthTokenService;
import com.xy.lucky.security.policy.AccessTokenPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 将访问令牌的业务校验委派给 {@link AuthTokenService}
 * （黑名单、版本号、签发侧元数据等与 {@code JwtUtil.validate} 互补）。
 */
@Component
@RequiredArgsConstructor
public final class AuthAccessTokenPolicy implements AccessTokenPolicy {

    private final AuthTokenService authTokenService;

    @Override
    public boolean verify(String accessToken) {
        return authTokenService.isAccessTokenValid(accessToken);
    }
}
