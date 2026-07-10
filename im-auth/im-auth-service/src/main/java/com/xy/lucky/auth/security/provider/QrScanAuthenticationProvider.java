package com.xy.lucky.auth.security.provider;

import com.xy.lucky.auth.domain.model.QRCode;
import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.token.QrScanAuthenticationToken;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.constants.IMConstant;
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
 * 二维码扫码认证提供者
 *
 * <p>处理 {@link QrScanAuthenticationToken} 类型的认证请求。
 * 完整校验流程：
 * <ol>
 *   <li>验证二维码ID和临时密码非空</li>
 *   <li>从 Redis 获取二维码记录，确认存在且未过期</li>
 *   <li>校验二维码状态必须为 {@code AUTHORIZED}</li>
 *   <li>比对临时密码与存储密码，防止未持有临时密码的第三方冒用</li>
 *   <li>从缓存加载用户信息，确认账户存在</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QrScanAuthenticationProvider implements AuthenticationProvider {

    private final AuthUserCacheHelper authUserCacheHelper;
    private final RedisCache redisCache;

    /**
     * 执行二维码扫码认证
     *
     * @param authentication 待认证令牌，principal=二维码ID，credentials=临时密码
     * @return 认证成功的令牌
     * @throws AuthenticationException 二维码无效、密码错误或用户不存在时抛出
     */
    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (authentication.isAuthenticated()) {
            return authentication;
        }

        String qrCodeId = (String) authentication.getPrincipal();
        String password = (String) authentication.getCredentials();

        validateInput(qrCodeId, password);

        QRCode qrCode = loadQrCode(qrCodeId);
        verifyQrCodeState(qrCode, password, qrCodeId);

        AuthUserCacheHelper.AuthUserSnapshot user = loadUser(qrCode.getUserId());

        log.debug("二维码认证成功: userId={}", user.userId());
        return new QrScanAuthenticationToken(user.userId(), null);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return QrScanAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private void validateInput(String qrCodeId, String password) {
        if (!StringUtils.hasText(qrCodeId)) {
            throw new AuthenticationFailException(ResultCode.AUTH_QRCODE_IS_INVALID);
        }
        if (!StringUtils.hasText(password)) {
            throw new AuthenticationFailException(ResultCode.AUTH_INVALID_CREDENTIALS);
        }
    }

    /**
     * 从 Redis 加载二维码记录，不存在则视为已过期
     *
     * @param qrCodeId 二维码 ID
     * @return 二维码记录
     */
    private QRCode loadQrCode(String qrCodeId) {
        QRCode qrCode = redisCache.take(IMConstant.QRCODE_KEY_PREFIX + qrCodeId);
        if (qrCode == null) {
            log.warn("二维码无效或已过期: qrCodeId={}", qrCodeId);
            throw new AuthenticationFailException(ResultCode.AUTH_QRCODE_IS_INVALID);
        }
        return qrCode;
    }

    /**
     * 校验二维码状态和临时密码
     *
     * <p>状态必须为 {@code AUTHORIZED}，且提供的临时密码与服务端存储的一致，
     * 防止截获二维码ID后在未扫码情况下伪造登录。
     *
     * @param qrCode   二维码记录
     * @param password 客户端提供的临时密码
     * @param qrCodeId 二维码 ID（仅用于日志）
     */
    private void verifyQrCodeState(QRCode qrCode, String password, String qrCodeId) {
        if (!IMConstant.QRCODE_AUTHORIZED.equals(qrCode.getStatus())) {
            log.warn("二维码状态异常，非 AUTHORIZED: qrCodeId={}, status={}", qrCodeId, qrCode.getStatus());
            throw new AuthenticationFailException(ResultCode.AUTH_QRCODE_IS_INVALID);
        }
        if (!password.equals(qrCode.getPassword())) {
            log.warn("二维码临时密码校验失败: qrCodeId={}", qrCodeId);
            throw new AuthenticationFailException(ResultCode.AUTH_INVALID_CREDENTIALS);
        }
    }

    /**
     * 加载并校验用户存在性
     *
     * @param userId 用户 ID
     * @return 用户快照
     */
    private AuthUserCacheHelper.AuthUserSnapshot loadUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            log.warn("二维码记录中缺少 userId");
            throw new AuthenticationFailException(ResultCode.AUTH_ACCOUNT_NOT_FOUND);
        }
        return authUserCacheHelper.requirePresentByUserId(userId);
    }
}
