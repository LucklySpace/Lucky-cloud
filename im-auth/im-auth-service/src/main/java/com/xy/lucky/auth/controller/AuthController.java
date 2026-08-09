package com.xy.lucky.auth.controller;

import com.xy.lucky.auth.api.dto.AuthUserIdQueryDto;
import com.xy.lucky.auth.api.dto.ChangePasswordDto;
import com.xy.lucky.auth.api.dto.LoginDto;
import com.xy.lucky.auth.api.dto.PasswordEncodeQueryDto;
import com.xy.lucky.auth.api.dto.QrCodeQueryDto;
import com.xy.lucky.auth.api.dto.QrCodeScanDto;
import com.xy.lucky.auth.api.dto.SliderCaptchaChallengeQueryDto;
import com.xy.lucky.auth.api.dto.SmsSendQueryDto;
import com.xy.lucky.auth.api.vo.AuthRefreshTokenVo;
import com.xy.lucky.auth.api.vo.LoginVo;
import com.xy.lucky.auth.api.vo.QRCodeVo;
import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;
import com.xy.lucky.auth.api.vo.UserVo;
import com.xy.lucky.auth.security.config.RSAKeyProperties;
import com.xy.lucky.auth.service.AuthService;
import com.xy.lucky.auth.utils.RequestContextUtil;
import com.xy.lucky.security.util.RSAUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 统一认证接口控制器
 *
 * <p>提供登录、登出、令牌刷新、密码修改、用户信息、短信验证码、RSA 公钥及二维码等接口。
 *
 * <p>二维码登录流程：
 * <ol>
 *   <li>桌面端请求 {@link #generateQRCode} 生成二维码并渲染</li>
 *   <li>桌面端轮询 {@link #getQRCodeStatus} 等待授权</li>
 *   <li>移动端扫码后调用 {@link #scanQRCode} 完成授权</li>
 *   <li>状态变为 {@code AUTHORIZED} 后，桌面端从状态响应中获取临时密码</li>
 *   <li>桌面端携带二维码 ID 和临时密码调用 {@link #login}（authType=scan）完成登录</li>
 * </ol>
 */
@Slf4j
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping({"/api/auth", "/api/{version}/auth"})
@Tag(name = "Auth", description = "统一认证接口")
public class AuthController {

    private final AuthService authService;
    private final RSAKeyProperties rsaKeyProperties;

    @PostMapping("/login")
    @Operation(summary = "统一登录", description = "支持表单(form)、短信(sms)、扫码(scan)等多种认证方式；"
            + "检测到异地/新设备时返回 needVerify=true 与 verifyTicket，须走二次验证补签令牌")
    public LoginVo login(@Valid @RequestBody LoginDto loginRequest, HttpServletRequest request) {
        // 入口日志:仅记录认证类型与设备类型等非敏感字段,绝不打印 principal(可能为手机号)/credentials
        log.info("统一登录请求: event=auth.login action=login status=received authType={} deviceType={}",
                loginRequest.getAuthType(), loginRequest.getDeviceType());
        return authService.login(loginRequest, request);
    }

    @PostMapping("/login/verify/sms")
    @Operation(summary = "登录二次验证-发送短信", description = "凭 verifyTicket 向账号绑定手机发送验证码，客户端不接触明文手机号")
    public Boolean loginVerifySms(@Valid @RequestBody com.xy.lucky.auth.api.dto.LoginVerifyDto request) {
        // 不打印 ticket(令牌类)与任何手机号
        log.info("登录二次验证发码请求: event=auth.login.verify action=send-sms status=received");
        return authService.sendLoginVerifySms(request.getTicket());
    }

    @PostMapping("/login/verify")
    @Operation(summary = "登录二次验证-校验并签发", description = "校验短信验证码，通过后返回完整登录结果（令牌+连接端点）")
    public LoginVo loginVerify(@Valid @RequestBody com.xy.lucky.auth.api.dto.LoginVerifyDto request,
                               HttpServletRequest httpServletRequest) {
        // 不打印 ticket 与短信验证码(code)
        log.info("登录二次验证校验请求: event=auth.login.verify action=verify status=received");
        return authService.verifyLogin(request, httpServletRequest);
    }

    @GetMapping("/qrcode")
    @Operation(summary = "生成认证二维码", description = "生成新的二维码凭证，返回渲染所需的 Base64 图片数据")
    @Parameters({
            @Parameter(name = "qrCode", description = "二维码唯一标识（客户端生成）", required = true, in = ParameterIn.QUERY)
    })
    public QRCodeVo generateQRCode(@Valid @ModelAttribute QrCodeQueryDto request) {
        log.info("生成认证二维码请求: event=auth.qrcode action=generate status=received qrCode={}", request.getQrCode());
        return authService.generateQRCode(request.getQrCode());
    }

    @PostMapping("/qrcode/scan")
    @Operation(summary = "二维码扫码授权", description = "移动端扫描并确认授权，将二维码状态流转为 AUTHORIZED")
    public QRCodeVo scanQRCode(@Valid @RequestBody QrCodeScanDto request) {
        log.info("二维码扫码授权请求: event=auth.qrcode action=scan status=received qrCode={}", request.getQrCode());
        return authService.scanQRCode(request);
    }

    @GetMapping("/qrcode/status")
    @Operation(summary = "轮询二维码状态", description = "桌面端轮询状态，授权后响应中携带一次性临时密码")
    @Parameters({
            @Parameter(name = "qrCode", description = "二维码唯一标识", required = true, in = ParameterIn.QUERY)
    })
    public QRCodeVo getQRCodeStatus(@Valid @ModelAttribute QrCodeQueryDto request) {
        // 桌面端高频轮询,降为 debug 避免刷屏
        log.debug("轮询二维码状态请求: event=auth.qrcode action=poll-status status=received qrCode={}", request.getQrCode());
        return authService.getQRCodeStatus(request.getQrCode());
    }

    @GetMapping("/info")
    @Operation(summary = "获取用户信息", description = "根据用户 ID 查询详细资料")
    @Parameters({
            @Parameter(name = "userId", description = "用户 ID", required = true, in = ParameterIn.QUERY)
    })
    public UserVo info(@Valid @ModelAttribute AuthUserIdQueryDto query) {
        log.info("获取用户信息请求: event=auth.user action=query-info status=received targetUserId={}", query.getUserId());
        return authService.info(query.getUserId());
    }

    @GetMapping("/sms")
    @Operation(summary = "发送登录验证码", description = "校验滑动验证码、手机号合法性并发送 6 位数字验证码（含频率限制）")
    @Parameters({
            @Parameter(name = "phone", description = "手机号码", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaChallengeId", description = "滑动验证码 challenge ID", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaToken", description = "滑动验证码一次性 token", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaDurationMs", description = "滑动耗时，毫秒", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaDistance", description = "滑动距离，像素", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaTrack", description = "滑动轨迹采样", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "captchaSignature", description = "滑动轨迹签名", required = true, in = ParameterIn.QUERY)
    })
    public Boolean sms(@Valid @ModelAttribute SmsSendQueryDto query, HttpServletRequest request) {
        String clientIp = RequestContextUtil.resolveClientIp(request);
        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        // 绝不打印手机号/滑块 token/轨迹/签名,仅记录设备标识用于关联
        log.info("发送登录验证码请求: event=auth.sms action=send status=received device={}", deviceId);
        return authService.sendSms(
                query.getPhone(),
                clientIp,
                deviceId,
                query.getCaptchaChallengeId(),
                query.getCaptchaToken(),
                query.getCaptchaDurationMs(),
                query.getCaptchaDistance(),
                query.getCaptchaTrack(),
                query.getCaptchaSignature());
    }

    @GetMapping("/slider/challenge")
    @Operation(summary = "签发滑动验证码 challenge", description = "签发短信发送前置的一次性滑动验证码 token")
    @Parameters({
            @Parameter(name = "phone", description = "手机号码", required = true, in = ParameterIn.QUERY)
    })
    public SliderCaptchaChallengeVo sliderChallenge(
            @Valid @ModelAttribute SliderCaptchaChallengeQueryDto query,
            HttpServletRequest request) {
        String clientIp = RequestContextUtil.resolveClientIp(request);
        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        // 不打印手机号,仅记录设备标识
        log.info("签发滑动验证码请求: event=auth.captcha action=issue-slider status=received device={}", deviceId);
        return authService.issueSliderCaptcha(query.getPhone(), clientIp, deviceId);
    }

    @GetMapping("/publickey")
    @Operation(summary = "获取 RSA 公钥", description = "前端使用此公钥对密码等敏感数据进行非对称加密后再提交")
    public Map<String, String> getPublicKey() {
        log.info("获取RSA公钥请求: event=auth.publickey action=get status=received");
        return authService.getPublicKey();
    }

    @GetMapping("/refresh/token")
    @Operation(summary = "刷新访问令牌", description = "使用有效的 refreshToken 换取新的令牌对")
    public AuthRefreshTokenVo refreshToken(HttpServletRequest request) {
        // refreshToken 从请求中读取,绝不打印其值
        log.info("刷新访问令牌请求: event=auth.token action=refresh status=received");
        return authService.refreshToken(request);
    }

    @GetMapping("/online")
    @Operation(summary = "在线状态查询", description = "判断指定用户当前是否在线")
    @Parameters({
            @Parameter(name = "userId", description = "用户 ID", required = true, in = ParameterIn.QUERY)
    })
    public Boolean isOnline(@Valid @ModelAttribute AuthUserIdQueryDto query) {
        log.info("在线状态查询请求: event=auth.online action=query status=received targetUserId={}", query.getUserId());
        return authService.isOnline(query.getUserId());
    }

    @GetMapping("/logout")
    @Operation(summary = "退出登录", description = "撤销当前会话的所有 Token 并清理相关缓存")
    public Boolean logout(HttpServletRequest request) {
        log.info("退出登录请求: event=auth.logout action=logout status=received");
        return authService.logout(request);
    }

    @PutMapping("/password")
    @Operation(summary = "修改密码", description = "校验旧密码后更新为新密码，并使该用户所有已签发令牌立即失效")
    public Boolean changePassword(
            @Valid @RequestBody ChangePasswordDto requestBody, HttpServletRequest request) {
        // 绝不打印新旧密码(即便已 RSA 加密)
        log.info("修改密码请求: event=auth.password action=change status=received");
        return authService.changePassword(requestBody, request);
    }

    @PostMapping("/password")
    @Operation(summary = "密码加密（调试用）", description = "使用服务端 RSA 公钥对密码明文加密，仅供开发调试")
    @Parameters({
            @Parameter(name = "password", description = "密码原文", required = true, in = ParameterIn.QUERY)
    })
    public String passwordEncode(@Valid @RequestBody PasswordEncodeQueryDto query) throws Exception {
        // 调试端点,不打印密码原文
        log.debug("密码加密调试请求: event=auth.password action=encode status=received");
        return RSAUtil.encrypt(query.getPassword(), rsaKeyProperties.getPublicKeyStr());
    }
}
