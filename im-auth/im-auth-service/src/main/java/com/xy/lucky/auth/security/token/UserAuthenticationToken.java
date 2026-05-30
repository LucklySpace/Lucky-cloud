package com.xy.lucky.auth.security.token;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/**
 * 账号密码认证令牌
 *
 * <p>继承 {@link UsernamePasswordAuthenticationToken}，用于区分业务上的"账号密码登录"
 * 与 Spring Security 内置的认证流程，使 {@link com.xy.lucky.auth.security.provider.UsernamePasswordAuthenticationProvider}
 * 能通过 {@code supports()} 精确匹配。
 */
public class UserAuthenticationToken extends UsernamePasswordAuthenticationToken {


    public UserAuthenticationToken(Object principal, Object credentials) {
        super(principal, credentials);
    }

}

