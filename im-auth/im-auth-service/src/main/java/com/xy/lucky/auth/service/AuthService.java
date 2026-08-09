package com.xy.lucky.auth.service;

import com.xy.lucky.auth.api.dto.AuthUserIdQueryDto;
import com.xy.lucky.auth.api.dto.ChangePasswordDto;
import com.xy.lucky.auth.api.dto.LoginDto;
import com.xy.lucky.auth.api.dto.PasswordEncodeQueryDto;
import com.xy.lucky.auth.api.dto.QrCodeQueryDto;
import com.xy.lucky.auth.api.dto.QrCodeScanDto;
import com.xy.lucky.auth.api.dto.SmsSendQueryDto;
import com.xy.lucky.auth.api.vo.AuthRefreshTokenVo;
import com.xy.lucky.auth.api.vo.LoginVo;
import com.xy.lucky.auth.api.vo.QRCodeVo;
import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;
import com.xy.lucky.auth.api.vo.UserVo;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;

/**
 * 统一身份认证服务接口
 *
 * <p>提供登录、令牌管理、二维码、用户信息等认证相关能力，
 * 支持账号密码（form）、手机短信（sms）、二维码扫码（scan）三种认证方式。
 */
public interface AuthService {

    /**
     * 统一登录入口，根据 {@link LoginDto#getAuthType()} 分发到对应认证逻辑
     *
     * @param loginRequest 登录请求（含认证类型、主体、凭证）
     * @param request      原始 HTTP 请求（用于提取 IP、设备 ID）
     * @return 登录结果（含 Token 对和 im-connect 端点列表）
     */
    LoginVo login(LoginDto loginRequest, HttpServletRequest request);

    /**
     * 查询指定用户的基本信息
     *
     * @param userId 用户唯一标识
     * @return 用户视图对象，不存在时返回空对象
     */
    UserVo info(Long userId);

    /**
     * 检查用户当前是否在线
     *
     * <p>通过判断 Redis 中是否存在用户缓存 Key 来确定在线状态。
     *
     * @param userId 用户唯一标识
     * @return true 表示在线
     */
    Boolean isOnline(Long userId);

    /**
     * 使用刷新令牌换取新的访问令牌
     *
     * <p>刷新令牌优先从请求头 {@code X-Refresh-Token} 读取，其次从参数中获取。
     *
     * @param request 包含刷新令牌的 HTTP 请求
     * @return 新的令牌对
     */
    AuthRefreshTokenVo refreshToken(HttpServletRequest request);

    /**
     * 生成一个新的登录二维码
     *
     * @param qrCodeId 二维码唯一标识（由客户端生成，用于后续轮询）
     * @return 二维码状态、Base64 图片和过期时间
     */
    QRCodeVo generateQRCode(String qrCodeId);

    /**
     * 手机端扫码并完成用户授权
     *
     * <p>将二维码状态从 {@code PENDING} 流转为 {@code AUTHORIZED}，
     * 并绑定授权的用户 ID。
     *
     * @param request 规范化的扫码授权请求
     * @return 授权结果
     */
    QRCodeVo scanQRCode(QrCodeScanDto request);

    /**
     * 轮询获取二维码的最新状态
     *
     * <p>若状态为 {@code AUTHORIZED}，服务端会生成一次性临时密码附在响应中，
     * 客户端凭此密码和二维码 ID 调用 {@link #login} 完成登录。
     *
     * @param qrCodeId 二维码唯一标识
     * @return 当前状态及（可选）临时密码
     */
    QRCodeVo getQRCodeStatus(String qrCodeId);

    /**
     * 获取 RSA 公钥（用于前端加密密码等敏感信息）
     *
     * @return 包含 {@code publicKey} 字段的 Map
     */
    Map<String, String> getPublicKey();

    /**
     * 签发短信发送前置滑动验证码 challenge。
     *
     * @param phone    手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return challenge ID、一次性 token 和过期时间
     */
    SliderCaptchaChallengeVo issueSliderCaptcha(String phone, String clientIp, String deviceId);

    /**
     * 发送登录短信验证码
     *
     * <p>先执行频率限制校验，通过后生成验证码并异步发送短信。
     *
     * @param phone    手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @param captchaChallengeId 滑动验证码 challenge ID
     * @param captchaToken       滑动验证码一次性 token
     * @param captchaDurationMs  滑动耗时
     * @param captchaDistance    滑动距离
     * @param captchaTrack       滑动轨迹
     * @param captchaSignature   滑动签名
     * @return true 表示发送成功
     */
    Boolean sendSms(
            String phone,
            String clientIp,
            String deviceId,
            String captchaChallengeId,
            String captchaToken,
            long captchaDurationMs,
            int captchaDistance,
            String captchaTrack,
            String captchaSignature);

    /**
     * 修改用户密码
     *
     * <p>修改成功后，当前用户所有已签发令牌将立即失效（通过令牌版本号实现），
     * 需要重新登录获取新令牌。
     *
     * @param request            修改密码请求（含 RSA 加密的旧/新密码）
     * @param httpServletRequest 原始 HTTP 请求（用于身份核验和撤销当前 Token）
     * @return true 表示修改成功
     */
    Boolean changePassword(ChangePasswordDto request, HttpServletRequest httpServletRequest);

    /**
     * 退出登录，撤销当前会话的所有令牌
     *
     * @param request 携带 access token 或 refresh token 的 HTTP 请求
     * @return true 表示成功撤销了至少一个令牌
     */
    Boolean logout(HttpServletRequest request);

    /**
     * 登录二次验证（异地 / 换设备挑战第二步）：校验短信验证码，通过后签发令牌。
     *
     * @param request 票据 + 验证码
     * @return 完整登录结果（含令牌与定向的连接端点）
     */
    LoginVo verifyLogin(com.xy.lucky.auth.api.dto.LoginVerifyDto request, HttpServletRequest httpServletRequest);

    /**
     * 登录二次验证：按票据向账号绑定手机发送验证码（客户端不接触明文手机号）。
     *
     * @param ticket 登录响应返回的 verifyTicket
     * @return true 表示发送成功
     */
    Boolean sendLoginVerifySms(String ticket);
}
