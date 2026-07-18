package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.api.dto.ChangePasswordDto;
import com.xy.lucky.auth.api.dto.LoginDto;
import com.xy.lucky.auth.api.dto.QrCodeScanDto;
import com.xy.lucky.auth.api.vo.AuthRefreshTokenVo;
import com.xy.lucky.auth.api.vo.ConnectEndpointVo;
import com.xy.lucky.auth.api.vo.LoginVo;
import com.xy.lucky.auth.api.vo.QRCodeVo;
import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;
import com.xy.lucky.auth.api.vo.UserVo;
import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.domain.mapper.AuthTokenMapper;
import com.xy.lucky.auth.domain.mapper.ConnectEndpointMapper;
import com.xy.lucky.auth.domain.mapper.QRCodeMapper;
import com.xy.lucky.auth.domain.mapper.UserDataAuthMapper;
import com.xy.lucky.auth.domain.model.QRCode;
import com.xy.lucky.auth.repository.AuthAccountRepository;
import com.xy.lucky.auth.security.config.RSAKeyProperties;
import com.xy.lucky.auth.security.domain.AuthRequestContext;
import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.helper.CryptoHelper;
import com.xy.lucky.auth.security.token.MobileAuthenticationToken;
import com.xy.lucky.auth.security.token.QrScanAuthenticationToken;
import com.xy.lucky.auth.security.token.UserAuthenticationToken;
import com.xy.lucky.auth.service.AuthService;
import com.xy.lucky.auth.service.AuthTokenService;
import com.xy.lucky.auth.service.RateLimitService;
import com.xy.lucky.auth.service.SliderCaptchaService;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.auth.service.TokenVersionService;
import com.xy.lucky.auth.utils.QRCodeUtil;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.auth.utils.RequestContextUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import com.xy.lucky.core.constants.ServiceNameConstants;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StopWatch;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 统一身份认证服务实现
 *
 * <p>核心职责：
 * <ul>
 *   <li>登录：多认证方式分发（表单/短信/二维码）→ 限流 → 认证 → 签发令牌</li>
 *   <li>令牌：刷新、撤销（退出登录、修改密码）</li>
 *   <li>二维码：生成、扫码确认、状态轮询</li>
 *   <li>用户：信息查询、在线状态检查</li>
 * </ul>
 *
 * <p>性能关键点：
 * <ul>
 *   <li>连接端点（im-connect）通过内存本地缓存+异步刷新，不阻塞登录主链路</li>
 *   <li>用户信息通过 {@link AuthUserCacheHelper} 短期缓存，减少 RPC 调用</li>
 * </ul>
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AuthServiceImpl implements AuthService {

    /**
     * 登录频率限制 Redis Key 前缀
     */
    private static final String RATE_LIMIT_PRINCIPAL_PREFIX = "im:auth:rate_limit:login:principal:";
    private static final String RATE_LIMIT_IP_PREFIX = "im:auth:rate_limit:login:ip:";
    private static final int LOGIN_RATE_LIMIT_MAX = 10;
    private static final long LOGIN_RATE_LIMIT_WINDOW_SEC = TimeUnit.MINUTES.toSeconds(5);

    private final AuthAccountRepository authAccountRepository;

    private final RedisCache redisCache;
    private final AuthenticationManager authenticationManager;
    private final AuthTokenService authTokenService;
    /**
     * 异步刷新连接端点时的互斥标志，防止并发重复刷新
     */
    private AtomicBoolean endpointRefreshing = new AtomicBoolean(false);
    private final RateLimitService rateLimitService;
    private final TokenVersionService tokenVersionService;
    private final DiscoveryClient discoveryClient;
    private final SmsService smsService;
    private final SliderCaptchaService sliderCaptchaService;
    private final CryptoHelper cryptoHelper;
    private final PasswordEncoder passwordEncoder;
    private final TaskExecutor taskExecutor;
    private final AuthUserCacheHelper authUserCacheHelper;
    private final UserDataAuthMapper userDataAuthMapper;
    private final AuthTokenMapper authTokenMapper;
    private final ConnectEndpointMapper connectEndpointMapper;
    private final QRCodeMapper qrCodeMapper;

    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    @org.springframework.beans.factory.annotation.Value("${auth.connect-endpoint-cache-seconds:10}")
    private long connectEndpointCacheSeconds;
    private final RSAKeyProperties rsaKeyProperties;
    /**
     * 连接端点本地缓存（volatile 保证可见性，record 保证不可变）
     */
    private volatile EndpointCache endpointCache = new EndpointCache(Collections.emptyList(), 0L);

    // ==================== 登录 ====================

    /**
     * 执行统一登录，支持表单、短信、二维码三种认证方式。
     *
     * <p>使用 {@link StopWatch} 分段计时并打日志；若存在 {@link MeterRegistry}，
     * 同时上报 Micrometer Timer {@code auth.login}（供 Actuator/Prometheus）。
     */
    @Override
    public LoginVo login(LoginDto req, HttpServletRequest request) {
        StopWatch watch = new StopWatch("auth.login");
        watch.setKeepTaskList(true);
        String authTypeLabel = sanitizeAuthTypeTag(req.getAuthType());
        Timer.Sample meterSample = meterRegistry != null ? Timer.start(meterRegistry) : null;
        AtomicReference<Long> formTokenVersionHint = new AtomicReference<>();

        try {
            IpDevice ctx = runTimed(watch, "prepare", () -> {
                String ip = RequestContextUtil.resolveClientIp(request);
                String dev = RequestContextUtil.resolveDeviceId(request, ip);
                return new IpDevice(ip, dev);
            });

            runTimed(watch, "rateLimit", () -> {
                if (IMConstant.AUTH_TYPE_FORM.equals(req.getAuthType()) && StringUtils.hasText(req.getPrincipal())) {
                    String pid = req.getPrincipal().trim();
                    CompletableFuture<Void> rateFuture = CompletableFuture.runAsync(
                            () -> enforceLoginRateLimit(req, ctx.ip()), taskExecutor);
                    CompletableFuture<Long> versionFuture = CompletableFuture.supplyAsync(
                            () -> tokenVersionService.getCurrentVersion(pid), taskExecutor);
                    CompletableFuture.allOf(rateFuture, versionFuture).join();
                    formTokenVersionHint.set(versionFuture.join());
                } else {
                    enforceLoginRateLimit(req, ctx.ip());
                }
            });

            Authentication auth = runTimed(watch, "authenticate", () ->
                    doAuthenticate(req, ctx.ip(), ctx.id()));

            Long versionHint = IMConstant.AUTH_TYPE_FORM.equals(req.getAuthType())
                    ? formTokenVersionHint.get()
                    : null;
            LoginVo result = runTimed(watch, "issueTokens", () ->
                    buildLoginResult(auth, ctx.id(), ctx.ip(), versionHint));

            runTimed(watch, "endpoints", () ->
                    result.setConnectEndpoints(fetchEndpointsFast()));

            logLoginTiming("success", req, auth.getPrincipal().toString(), watch, authTypeLabel, null);
            recordLoginMeter(meterSample, authTypeLabel, "success");
            return result;
        } catch (AuthenticationFailException ex) {
            logLoginTiming("failure", req, null, watch, authTypeLabel,
                    "code_" + ex.getResultCode().getCode());
            recordLoginMeter(meterSample, authTypeLabel, "failure");
            throw ex;
        } catch (RuntimeException ex) {
            logLoginTiming("error", req, null, watch, authTypeLabel, ex.getClass().getSimpleName());
            recordLoginMeter(meterSample, authTypeLabel, "error");
            throw ex;
        }
    }

    private record IpDevice(String ip, String id) {
    }

    private void runTimed(StopWatch watch, String task, Runnable action) {
        watch.start(task);
        try {
            action.run();
        } finally {
            if (watch.isRunning()) {
                watch.stop();
            }
        }
    }

    private <T> T runTimed(StopWatch watch, String task, Supplier<T> supplier) {
        watch.start(task);
        try {
            return supplier.get();
        } finally {
            if (watch.isRunning()) {
                watch.stop();
            }
        }
    }

    private void logLoginTiming(String outcome,
                                LoginDto req,
                                String userId,
                                StopWatch watch,
                                String authTypeLabel,
                                String errorHint) {
        long totalMs = watch.getTotalTimeMillis();
        String breakdown = formatLoginTaskBreakdown(watch);
        if ("success".equals(outcome)) {
            log.info("login.performance outcome=success auth_type={} principal_len={} userId={} totalMs={} tasks=[{}]",
                    authTypeLabel, principalLen(req), userId, totalMs, breakdown);
        } else {
            log.warn("login.performance outcome={} auth_type={} principal_len={} totalMs={} tasks=[{}] err={}",
                    outcome, authTypeLabel, principalLen(req), totalMs, breakdown,
                    errorHint != null ? errorHint : "n/a");
        }
    }

    private static int principalLen(LoginDto req) {
        String p = req != null ? req.getPrincipal() : null;
        return p != null ? p.length() : 0;
    }

    private void recordLoginMeter(Timer.Sample sample, String authTypeLabel, String outcome) {
        if (sample == null || meterRegistry == null) {
            return;
        }
        sample.stop(Timer.builder("auth.login")
                .description("Unified login latency")
                .tag("auth_type", authTypeLabel)
                .tag("outcome", outcome)
                .register(meterRegistry));
    }

    private static String sanitizeAuthTypeTag(String authType) {
        if (!StringUtils.hasText(authType)) {
            return "unknown";
        }
        return authType.trim();
    }

    private static String formatLoginTaskBreakdown(StopWatch watch) {
        return Arrays.stream(watch.getTaskInfo())
                .map(t -> t.getTaskName() + "=" + t.getTimeMillis() + "ms")
                .collect(Collectors.joining(", "));
    }

    /**
     * 对登录主体（用户名/手机号）和客户端 IP 进行双维度频率限制
     *
     * <p>5 分钟窗口内最多 10 次，超出即拒绝，防止暴力破解和撞库攻击。
     */
    private void enforceLoginRateLimit(LoginDto req, String clientIp) {
        String principal = Optional.ofNullable(req.getPrincipal()).orElse("");
        String principalKey = RATE_LIMIT_PRINCIPAL_PREFIX + DigestUtils.sha256Hex(principal);
        String ipKey = RATE_LIMIT_IP_PREFIX + Optional.ofNullable(clientIp).orElse("");
        rateLimitService.enforceDualKeyFixedWindow(
                principalKey,
                ipKey,
                LOGIN_RATE_LIMIT_MAX,
                Duration.ofSeconds(LOGIN_RATE_LIMIT_WINDOW_SEC));
    }

    /**
     * 根据 authType 将认证请求分发给对应的 AuthenticationProvider
     *
     * @param req      登录请求
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return 认证成功的 Authentication 对象
     */
    private Authentication doAuthenticate(LoginDto req, String clientIp, String deviceId) {
        try {
            return switch (req.getAuthType()) {
                case IMConstant.AUTH_TYPE_FORM -> authenticationManager.authenticate(
                        new UserAuthenticationToken(req.getPrincipal(), req.getCredentials()));
                case IMConstant.AUTH_TYPE_SMS -> {
                    MobileAuthenticationToken token = new MobileAuthenticationToken(
                            req.getPrincipal(), req.getCredentials());
                    token.setDetails(new AuthRequestContext(clientIp, deviceId));
                    yield authenticationManager.authenticate(token);
                }
                case IMConstant.AUTH_TYPE_QR -> authenticationManager.authenticate(
                        new QrScanAuthenticationToken(req.getPrincipal(), req.getCredentials()));
                default -> throw new AuthenticationFailException(ResultCode.AUTH_UNSUPPORTED_TYPE);
            };
        } catch (AuthenticationFailException ex) {
            log.warn("认证失败 [{}]: {}", req.getAuthType(), ex.getResultCode().getCode());
            throw ex;
        } catch (Exception ex) {
            log.error("认证系统异常 [{}]: {}", req.getAuthType(), ex.getMessage(), ex);
            throw new AuthenticationFailException(ResultCode.AUTH_AUTHENTICATION_FAILED);
        }
    }

    /**
     * 根据认证结果签发令牌，构建登录响应
     */
    private LoginVo buildLoginResult(Authentication auth, String deviceId, String clientIp, Long tokenVersionHint) {
        String userId = auth.getPrincipal().toString();
        AuthTokenPair pair = authTokenService.issueTokens(userId, deviceId, clientIp, tokenVersionHint);
        return authTokenMapper.toLoginVo(userId != null ? Long.valueOf(userId) : null, pair);
    }

    // ==================== 连接端点 ====================

    /**
     * 快速返回连接端点（优先命中本地内存缓存，过期后异步刷新）
     *
     * <p>缓存未命中时立即返回旧值，不阻塞当前请求。
     */
    private List<ConnectEndpointVo> fetchEndpointsFast() {
        long ttlMs = Math.max(1L, connectEndpointCacheSeconds) * 1000L;
        long now = System.currentTimeMillis();
        EndpointCache current = endpointCache;
        if (current.expireAtMs > now) {
            return current.endpoints;
        }
        triggerAsyncEndpointRefresh(ttlMs);
        return current.endpoints;
    }

    private void triggerAsyncEndpointRefresh(long ttlMs) {
        if (!endpointRefreshing.compareAndSet(false, true)) {
            return;
        }
        taskExecutor.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                if (endpointCache.expireAtMs > now) {
                    return;
                }
                List<ConnectEndpointVo> fresh = loadEndpointsFromDiscovery();
                endpointCache = new EndpointCache(fresh, now + ttlMs);
            } catch (Exception ex) {
                log.warn("异步刷新连接端点失败: {}", ex.getMessage());
            } finally {
                endpointRefreshing.set(false);
            }
        });
    }

    /**
     * 从注册中心加载 im-connect 实例，每个 Broker 随机取一个，最多返回 3 个
     *
     * <p>按 brokerId 分组可避免同一物理节点被重复选中，实现简单的负载均衡。
     */
    private List<ConnectEndpointVo> loadEndpointsFromDiscovery() {
        List<ServiceInstance> instances = discoveryClient.getInstances(ServiceNameConstants.SVC_IM_CONNECT);
        if (CollectionUtils.isEmpty(instances)) {
            return Collections.emptyList();
        }
        return instances.stream()
                .collect(Collectors.groupingBy(inst ->
                        inst.getMetadata().getOrDefault(NacosMetadataConstants.BROKER_ID, inst.getHost())))
                .values().stream()
                .map(group -> group.get(ThreadLocalRandom.current().nextInt(group.size())))
                .collect(Collectors.collectingAndThen(Collectors.toList(), list -> {
                    Collections.shuffle(list);
                    return list.stream();
                }))
                .limit(3)
                .map(this::toEndpointMetadata)
                .toList();
    }

    private ConnectEndpointVo toEndpointMetadata(ServiceInstance instance) {
        return connectEndpointMapper.toConnectEndpointVo(instance);
    }

    /**
     * 查询用户基本信息
     *
     * @param userId 用户 ID
     * @return 用户视图对象，不存在时返回空对象
     */
    @Override
    public UserVo info(Long userId) {
        log.debug("查询用户信息: userId={}", userId);
        return Optional.ofNullable(authAccountRepository.findUserDataById(userId))
                .map(userDataAuthMapper::toUserVo)
                .orElseGet(UserVo::new);
    }

    // ==================== 用户信息 ====================

    /**
     * 检查用户是否在线（通过 Redis 用户缓存 Key 判断）
     *
     * @param userId 用户 ID
     * @return true 表示在线
     */
    @Override
    public Boolean isOnline(Long userId) {
        boolean online = redisCache.hasKey(IMConstant.USER_CACHE_PREFIX + userId);
        log.debug("在线状态检查: userId={}, online={}", userId, online);
        return online;
    }

    /**
     * 使用刷新令牌获取新的访问令牌
     *
     * <p>令牌优先从请求头 {@code X-Refresh-Token} 读取，其次从参数中获取。
     *
     * @param request HTTP 请求
     * @return 新的令牌对
     */
    @Override
    public AuthRefreshTokenVo refreshToken(HttpServletRequest request) {
        String refreshToken = authTokenService.resolveRefreshToken(request).orElse(null);

        if (!StringUtils.hasText(refreshToken)) {
            log.warn("刷新令牌失败：请求中未包含 refresh token");
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_NULL);
        }

        String clientIp = RequestContextUtil.resolveClientIp(request);
        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        AuthTokenPair pair = authTokenService.refreshTokens(refreshToken, clientIp, deviceId);
        log.info("令牌刷新成功");

        return authTokenMapper.toRefreshVo(pair);
    }

    // ==================== 令牌管理 ====================

    /**
     * 获取用于前端加密的 RSA 公钥
     *
     * @return 包含 Base64 公钥字符串的 Map
     */
    @Override
    public Map<String, String> getPublicKey() {
        return Map.of("publicKey", rsaKeyProperties.getPublicKeyStr());
    }

    /**
     * 退出登录，撤销当前请求中携带的所有令牌
     *
     * @param request HTTP 请求（需携带 access token 或 refresh token）
     * @return true 表示至少撤销了一个令牌
     */
    @Override
    public Boolean logout(HttpServletRequest request) {
        String accessToken = authTokenService.resolveAccessToken(request).orElse(null);

        String refreshToken = authTokenService.resolveRefreshToken(request).orElse(null);

        if (!StringUtils.hasText(accessToken) && !StringUtils.hasText(refreshToken)) {
            return Boolean.FALSE;
        }
        authTokenService.revokeTokens(accessToken, refreshToken);
        log.info("用户退出登录成功");
        return Boolean.TRUE;
    }

    /**
     * 修改用户密码
     *
     * <p>安全策略：
     * <ol>
     *   <li>校验请求者身份（JWT userId 必须与目标 userId 一致）</li>
     *   <li>RSA 解密旧/新密码，校验旧密码正确性，确保新旧密码不同</li>
     *   <li>更新密码后清理用户缓存、递增令牌版本号（使所有已签发令牌失效）</li>
     *   <li>撤销当前会话 Token</li>
     * </ol>
     *
     * @param request            修改密码请求（含 RSA 加密的旧/新密码）
     * @param httpServletRequest 原始 HTTP 请求（用于提取当前会话 Token）
     * @return true 表示修改成功
     */
    @Override
    public Boolean changePassword(ChangePasswordDto request, HttpServletRequest httpServletRequest) {
        Long userId = request.getUserId();
        if (userId == null) {
            throw new AuthenticationFailException(ResultCode.AUTH_VALIDATION_INCOMPLETE);
        }

        String requesterUserId = resolveUserIdFromToken(httpServletRequest);
        if (!StringUtils.hasText(requesterUserId)) {
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_INVALID);
        }
        if (!userId.equals(Long.valueOf(requesterUserId))) {
            throw new AuthenticationFailException(ResultCode.AUTH_NOT_ACCOUNT_OWNER);
        }

        ImUserPo user = Optional.ofNullable(authAccountRepository.findAccountById(userId))
                .orElseThrow(() -> new AuthenticationFailException(ResultCode.AUTH_ACCOUNT_NOT_FOUND));

        String oldPassword = cryptoHelper.decrypt(request.getOldPassword());
        String newPassword = cryptoHelper.decrypt(request.getNewPassword());
        if (!StringUtils.hasText(oldPassword) || !StringUtils.hasText(newPassword)
                || oldPassword.equals(newPassword)) {
            throw new AuthenticationFailException(ResultCode.AUTH_VALIDATION_INCOMPLETE);
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new AuthenticationFailException(ResultCode.AUTH_INVALID_CREDENTIALS);
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        if (!authAccountRepository.updateAccount(user)) {
            throw new AuthenticationFailException(ResultCode.AUTH_OPERATION_FAILED);
        }

        // 清理缓存、踢出所有会话
        String userIdStr = String.valueOf(userId);
        authUserCacheHelper.evictByUserId(userIdStr);
        tokenVersionService.incrementVersion(userIdStr);

        // 撤销当前请求携带的 Token
        String accessToken = authTokenService.resolveAccessToken(httpServletRequest).orElse(null);
        String refreshToken = authTokenService.resolveRefreshToken(httpServletRequest).orElse(null);
        authTokenService.revokeTokens(accessToken, refreshToken);

        log.info("密码修改成功: userId={}", userId);
        return Boolean.TRUE;
    }

    /**
     * 从请求中解析访问令牌并获取其 userId（用于权限自检）
     *
     * @param request HTTP 请求
     * @return userId，令牌无效时返回 null
     */
    private String resolveUserIdFromToken(HttpServletRequest request) {
        String accessToken = authTokenService.resolveAccessToken(request).orElse(null);
        if (!StringUtils.hasText(accessToken) || !authTokenService.isAccessTokenValid(accessToken)) {
            return null;
        }
        return JwtUtil.getUsername(accessToken);
    }

    /**
     * 生成登录二维码
     *
     * <p>将二维码状态记录存入 Redis（有效期 3 分钟），并返回 Base64 编码的图片。
     *
     * @param qrCodeId 二维码唯一标识（由客户端生成）
     * @return 包含 Base64 图片和过期时间的结果
     */
    @Override
    public QRCodeVo generateQRCode(String qrCodeId) {
        log.info("生成二维码: qrCodeId={}", qrCodeId);
        String redisKey = IMConstant.QRCODE_KEY_PREFIX + qrCodeId;
        String imageBase64 = generateQRImageBase64(redisKey);

        QRCode qr = QRCode.builder()
                .code(qrCodeId)
                .status(IMConstant.QRCODE_PENDING)
                .createdAt(System.currentTimeMillis())
                .build();
        if (!redisCache.setIfAbsent(redisKey, qr, 3, TimeUnit.MINUTES)) {
            log.warn("二维码重复生成被拒绝: qrCodeId={}", qrCodeId);
            throw new AuthenticationFailException(ResultCode.AUTH_QRCODE_DUPLICATE);
        }

        return qrCodeMapper.toGeneratedVo(
                qrCodeId,
                IMConstant.QRCODE_PENDING,
                imageBase64,
                System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(3)
        );
    }

    // ==================== 二维码 ====================

    /**
     * 手机端扫码并授权
     *
     * <p>状态流转：{@code PENDING} → {@code AUTHORIZED}，有效期缩短为 30 秒，
     * 要求桌面端尽快完成轮询和登录。
     *
     * @param request 扫码授权请求（含 qrCode 与 userId）
     * @return 授权结果
     */
    @Override
    public QRCodeVo scanQRCode(QrCodeScanDto request) {
        String qrCodeId = request.getQrCode();
        String userId = request.getUserId() != null ? String.valueOf(request.getUserId()) : null;
        log.info("二维码扫码授权: qrCodeId={}, userId={}", qrCodeId, userId);

        String redisKey = IMConstant.QRCODE_KEY_PREFIX + qrCodeId;
        QRCode qr = redisCache.get(redisKey);
        if (qr == null) {
            log.warn("二维码不存在或已过期: qrCodeId={}", qrCodeId);
            return qrCodeMapper.toStatusVo(qrCodeId, IMConstant.QRCODE_EXPIRED);
        }
        if (!IMConstant.QRCODE_PENDING.equals(qr.getStatus())) {
            log.warn("二维码状态不允许扫码授权: qrCodeId={}, status={}", qrCodeId, qr.getStatus());
            return qrCodeMapper.toStatusVo(qrCodeId, qr.getStatus());
        }

        qr.setStatus(IMConstant.QRCODE_AUTHORIZED)
                .setUserId(userId)
                .setScannedAt(System.currentTimeMillis());
        redisCache.set(redisKey, qr, 30, TimeUnit.SECONDS);

        log.info("二维码授权成功: qrCodeId={}, userId={}", qrCodeId, userId);
        return qrCodeMapper.toAuthorizedScanVo(
                qrCodeId,
                IMConstant.QRCODE_AUTHORIZED,
                System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(30)
        );
    }

    /**
     * 桌面端轮询二维码状态
     *
     * <p>若二维码已被授权（{@code AUTHORIZED}），服务端生成一次性临时密码并附在响应中，
     * 桌面端使用此密码和二维码ID调用登录接口完成扫码登录，临时密码 20 秒内有效。
     *
     * @param qrCodeId 二维码唯一标识
     * @return 包含当前状态和（可选）临时密码的结果
     */
    @Override
    public QRCodeVo getQRCodeStatus(String qrCodeId) {
        String redisKey = IMConstant.QRCODE_KEY_PREFIX + qrCodeId;
        QRCode qr = redisCache.get(redisKey);
        if (qr == null) {
            return qrCodeMapper.toStatusVo(qrCodeId, IMConstant.QRCODE_EXPIRED);
        }

        if (IMConstant.QRCODE_AUTHORIZED.equals(qr.getStatus())) {
            if (StringUtils.hasText(qr.getPassword())) {
                return qrCodeMapper.toStatusVo(qrCodeId, IMConstant.QRCODE_AUTHORIZED);
            }
            String tempPwd = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            qr.setPassword(tempPwd).setLoggedInAt(System.currentTimeMillis());
            redisCache.set(redisKey, qr, 20, TimeUnit.SECONDS);
            log.info("二维码临时密码已签发: qrCodeId={}", qrCodeId);

            return qrCodeMapper.toAuthorizedStatusVo(
                    qrCodeId,
                    IMConstant.QRCODE_AUTHORIZED,
                    System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(20),
                    Map.of("password", tempPwd)
            );
        }

        return qrCodeMapper.toStatusVo(qrCodeId, qr.getStatus());
    }

    /**
     * 发送短信验证码
     *
     * @param phone    手机号
     * @param clientIp 客户端 IP
     * @param deviceId 设备 ID
     * @return true 表示发送成功
     */
    @Override
    public SliderCaptchaChallengeVo issueSliderCaptcha(String phone, String clientIp, String deviceId) {
        return sliderCaptchaService.issue(phone, clientIp, deviceId);
    }

    /**
     * 发送短信验证码
     *
     * @param phone              手机号
     * @param clientIp           客户端 IP
     * @param deviceId           设备 ID
     * @param captchaChallengeId 滑动验证码 challenge ID
     * @param captchaToken       滑动验证码一次性 token
     * @param captchaDurationMs  滑动耗时
     * @param captchaDistance    滑动距离
     * @param captchaTrack       滑动轨迹
     * @param captchaSignature   滑动签名
     * @return true 表示发送成功
     */
    @Override
    public Boolean sendSms(
            String phone,
            String clientIp,
            String deviceId,
            String captchaChallengeId,
            String captchaToken,
            long captchaDurationMs,
            int captchaDistance,
            String captchaTrack,
            String captchaSignature) {
        try {
            sliderCaptchaService.verifyAndConsume(
                    captchaChallengeId,
                    captchaToken,
                    phone,
                    clientIp,
                    deviceId,
                    captchaDurationMs,
                    captchaDistance,
                    captchaTrack,
                    captchaSignature);
            return smsService.sendMessage(phone, clientIp, deviceId);
        } catch (AuthenticationFailException ex) {
            throw ex;
        } catch (Exception e) {
            log.error("短信发送异常: phone={}", phone, e);
            throw new AuthenticationFailException(ResultCode.AUTH_SMS_ERROR);
        }
    }

    // ==================== 短信 ====================

    /**
     * 生成二维码图片并返回 Base64 字符串
     *
     * @param content 二维码内容（通常为 Redis Key）
     * @return Base64 编码的图片字符串（含 data URI 前缀）
     */
    private String generateQRImageBase64(String content) {
        try {
            return QRCodeUtil.generateQRCodeBase64(content, "png");
        } catch (Exception e) {
            log.error("二维码图片生成失败: content={}", content, e);
            throw new AuthenticationFailException(ResultCode.AUTH_OPERATION_FAILED);
        }
    }

    // ==================== 工具方法 ====================

    /**
     * 连接端点本地缓存条目（不可变，天然线程安全）
     */
    private record EndpointCache(List<ConnectEndpointVo> endpoints, long expireAtMs) {
    }
}
