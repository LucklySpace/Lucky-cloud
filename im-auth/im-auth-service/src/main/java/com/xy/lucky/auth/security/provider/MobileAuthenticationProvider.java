package com.xy.lucky.auth.security.provider;

import com.xy.lucky.auth.security.domain.AuthRequestContext;
import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.helper.CryptoHelper;
import com.xy.lucky.auth.security.token.MobileAuthenticationToken;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 手机验证码认证提供者
 *
 * <p>处理 {@link MobileAuthenticationToken} 类型的认证请求。
 * 流程：解密验证码 → 原子校验消费验证码（含设备/IP 绑定） → 查询用户 → 返回已认证令牌。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MobileAuthenticationProvider implements AuthenticationProvider {

    private final AuthUserCacheHelper authUserCacheHelper;
    private final CryptoHelper cryptoHelper;
    private final SmsService smsService;

    /**
     * 执行手机验证码认证
     *
     * @param authentication 待认证令牌，principal=手机号，credentials=RSA密文验证码，
     *                       details={@link AuthRequestContext}（含 IP 和设备 ID）
     * @return 认证成功的令牌（principal 替换为 userId）
     * @throws AuthenticationException 参数缺失、验证码错误/过期/锁定或用户不存在时抛出
     */
    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (authentication.isAuthenticated()) {
            return authentication;
        }

        String phone = (String) authentication.getPrincipal();
        String encryptedCode = (String) authentication.getCredentials();

        validateInput(phone, encryptedCode);
        verifyCode(phone, encryptedCode, authentication.getDetails());

        AuthUserCacheHelper.AuthUserSnapshot user = authUserCacheHelper.requirePresentByMobile(phone);

        log.debug("手机验证码认证成功: userId={}", user.userId());
        return new MobileAuthenticationToken(user.userId(), null);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return MobileAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private void validateInput(String phone, String code) {
        if (!StringUtils.hasText(phone) || !StringUtils.hasText(code)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VALIDATION_INCOMPLETE);
        }
    }

    /**
     * 解密验证码并通过 Lua 脚本原子校验消费
     *
     * @param phone         手机号
     * @param encryptedCode RSA 密文验证码
     * @param details       认证上下文（含 IP 和设备 ID）
     */
    private void verifyCode(String phone, String encryptedCode, Object details) {
        String plainCode = cryptoHelper.decrypt(encryptedCode);
        AuthRequestContext ctx = details instanceof AuthRequestContext c ? c : null;
        String clientIp = ctx != null ? ctx.getClientIp() : null;
        String deviceId = ctx != null ? ctx.getDeviceId() : null;

        SmsService.VerifyResult result = smsService.verifyAndConsume(phone, plainCode, deviceId, clientIp);
        switch (result) {
            case OK -> { /* 校验通过，继续 */ }
            case LOCKED -> throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_LOCKED);
            default -> throw new AuthenticationFailException(ResultCode.AUTH_CAPTCHA_ERROR);
        }
    }
}
