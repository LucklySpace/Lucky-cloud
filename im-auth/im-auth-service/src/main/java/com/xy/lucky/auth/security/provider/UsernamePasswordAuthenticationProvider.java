package com.xy.lucky.auth.security.provider;

import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.helper.CryptoHelper;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 用户名密码认证提供者
 *
 * <p>处理 {@link UsernamePasswordAuthenticationToken} 类型的认证请求。
 * 流程：解密 RSA 密文 → 从缓存加载用户 → 校验密码 → 返回已认证令牌。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UsernamePasswordAuthenticationProvider implements AuthenticationProvider {

    private final AuthUserCacheHelper authUserCacheHelper;
    private final CryptoHelper cryptoHelper;
    /**
     * 使用 Spring 托管的 PasswordEncoder（DelegatingPasswordEncoder，支持多算法兼容）
     */
    private final PasswordEncoder passwordEncoder;

    /**
     * 执行用户名密码认证
     *
     * @param authentication 待认证的令牌，principal=用户ID，credentials=RSA密文密码
     * @return 认证成功的令牌
     * @throws AuthenticationException 用户不存在或密码错误时抛出
     */
    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String userId = (String) authentication.getPrincipal();
        String encryptedPassword = (String) authentication.getCredentials();

        AuthUserCacheHelper.AuthUserSnapshot user = authUserCacheHelper.requirePresentByUserId(userId);
        String decryptedPassword = cryptoHelper.decrypt(encryptedPassword);

        if (!passwordEncoder.matches(decryptedPassword, user.password())) {
            log.warn("密码校验失败: userId={}", userId);
            throw new AuthenticationFailException(ResultCode.AUTH_INVALID_CREDENTIALS);
        }

        log.debug("账号密码认证成功: userId={}", userId);
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken(user.userId(), user.password(), null);
        token.setDetails(authentication.getDetails());
        return token;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
