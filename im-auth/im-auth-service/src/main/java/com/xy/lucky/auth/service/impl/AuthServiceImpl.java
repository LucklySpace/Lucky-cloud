package com.xy.lucky.auth.service.impl;

import com.xy.lucky.address.AreaUtils;
import com.xy.lucky.address.IPUtils;
import com.xy.lucky.address.enums.AreaTypeEnum;
import com.xy.lucky.auth.api.dto.ChangePasswordDto;
import com.xy.lucky.auth.api.dto.LoginDto;
import com.xy.lucky.auth.api.dto.LoginVerifyDto;
import com.xy.lucky.auth.api.dto.QrCodeScanDto;
import com.xy.lucky.auth.api.vo.*;
import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import com.xy.lucky.auth.domain.mapper.AuthTokenMapper;
import com.xy.lucky.auth.domain.mapper.ConnectEndpointMapper;
import com.xy.lucky.auth.domain.mapper.QRCodeMapper;
import com.xy.lucky.auth.domain.mapper.UserDataAuthMapper;
import com.xy.lucky.auth.domain.model.QRCode;
import com.xy.lucky.auth.repository.AuthAccountRepository;
import com.xy.lucky.auth.risk.AuthRiskGuard;
import com.xy.lucky.auth.security.anomaly.LoginAnomalyDetector;
import com.xy.lucky.auth.security.anomaly.LoginAuditRecorder;
import com.xy.lucky.auth.security.config.RSAKeyProperties;
import com.xy.lucky.auth.security.domain.AuthRequestContext;
import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.helper.CryptoHelper;
import com.xy.lucky.auth.security.token.MobileAuthenticationToken;
import com.xy.lucky.auth.security.token.QrScanAuthenticationToken;
import com.xy.lucky.auth.security.token.UserAuthenticationToken;
import com.xy.lucky.auth.service.*;
import com.xy.lucky.auth.utils.QRCodeUtil;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.auth.utils.RequestContextUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.constants.ServiceNameConstants;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.security.exception.AuthenticationFailException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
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

import java.net.URI;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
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
    private final AtomicBoolean endpointRefreshing = new AtomicBoolean(false);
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
    private final ConnectEndpointDirector connectEndpointDirector;
    private final ConnectRegionResolver connectRegionResolver;
    private final ClientConfigProvider clientConfigProvider;
    private final ConnectLoadSnapshotService connectLoadSnapshotService;
    private final LoginSecurityService loginSecurityService;
    private final AuthRiskGuard authRiskGuard;
    private final LoginAnomalyDetector loginAnomalyDetector;
    private final LoginAuditRecorder loginAuditRecorder;
    private final QRCodeMapper qrCodeMapper;

    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    @org.springframework.beans.factory.annotation.Value("${auth.connect-endpoint-cache-seconds:10}")
    private long connectEndpointCacheSeconds;
    @org.springframework.beans.factory.annotation.Value("${auth.connect-routing.fallback-ws-endpoint:}")
    private String fallbackWsEndpoint;
    /**
     * 路由表读模式：灰度期决定在线判定走 Hash 桶 HEXISTS 还是旧 String 键 hasKey。默认旧行为。
     */
    @org.springframework.beans.factory.annotation.Value("${lucky.im.route.read-mode:STRING_ONLY}")
    private RouteReadMode routeReadMode = RouteReadMode.STRING_ONLY;
    private final RSAKeyProperties rsaKeyProperties;
    /**
     * 连接端点本地缓存（volatile 保证可见性，record 保证不可变）
     */
    private volatile EndpointCache endpointCache = new EndpointCache(Collections.emptyList(), 0L);

    @PostConstruct
    void validateConnectRoutingConfiguration() {
        if (!isValidPublicWsEndpoint(fallbackWsEndpoint)) {
            throw new IllegalStateException(
                    "auth.connect-routing.fallback-ws-endpoint must be a complete ws:// or wss:// URL");
        }
    }

    // ==================== 登录 ====================

    private static Long parseUserId(String userId) {
        try {
            return Long.valueOf(userId);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private record IpDevice(String ip, String id) {
    }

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
                    awaitAll(rateFuture, versionFuture);
                    formTokenVersionHint.set(versionFuture.join());
                } else {
                    enforceLoginRateLimit(req, ctx.ip());
                }
            });

            Authentication auth = runTimed(watch, "authenticate", () ->
                    doAuthenticate(req, ctx.ip(), ctx.id()));

            // 登录安全：异地 / 换设备评估。仅 form 需评估（sms 本身即手机验证、scan 由已登录移动端确认，
            // 二者只记录画像）。触发挑战时不签发令牌，返回 verifyTicket 走短信二次验证。
            LoginSecurityService.LoginContext securityCtx =
                    buildSecurityContext(req, auth.getPrincipal().toString(), ctx);
            RiskDecision riskDecision = runTimed(watch, "risk", () -> authRiskGuard.checkLogin(
                    parseUserId(securityCtx.userId()), req.getPrincipal(), ctx.id(), ctx.ip(), req.getAuthType()));
            authRiskGuard.assertLoginAllowed(riskDecision);
            if (IMConstant.AUTH_TYPE_FORM.equals(req.getAuthType())) {
                LoginSecurityService.Assessment assessment = runTimed(watch, "security", () ->
                        authRiskGuard.requiresChallenge(riskDecision)
                                ? loginSecurityService.challenge(securityCtx, LoginSecurityService.Reason.RISK_CONTROL)
                                : loginSecurityService.assess(securityCtx));
                if (assessment.needVerify()) {
                    logLoginTiming("challenge", req, auth.getPrincipal().toString(), watch, authTypeLabel,
                            "reason_" + assessment.reason());
                    recordLoginMeter(meterSample, authTypeLabel, "challenge");
                    loginAuditRecorder.challenge(auth.getPrincipal().toString(), req.getPrincipal(),
                            req.getAuthType(), securityCtx, assessment.reason().name());
                    return new LoginVo()
                            .setNeedVerify(true)
                            .setVerifyTicket(assessment.ticket())
                            .setVerifyReason(assessment.reason().name())
                            .setMaskedMobile(assessment.maskedMobile());
                }
            } else {
                if (authRiskGuard.requiresChallenge(riskDecision)) {
                    throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
                }
                loginSecurityService.recordLogin(securityCtx);
            }

            // 登录异常检测（ITDR）：新设备/新省份/不可能行程/密码喷洒 → 风险定级并落审计
            LoginAnomalyDetector.Result anomaly = loginAnomalyDetector.detectOnSuccess(
                    securityCtx.userId(), securityCtx.deviceKey(), securityCtx.regionId(), securityCtx.clientIp());
            loginAuditRecorder.success(auth.getPrincipal().toString(), req.getPrincipal(),
                    req.getAuthType(), securityCtx, anomaly);
            if (anomaly.isHigh()) {
                log.warn("高风险登录: event=auth.login action=anomaly status=high userId={} anomalies={} ip={} region={}",
                        securityCtx.userId(), anomaly.anomaliesCsv(), securityCtx.clientIp(), securityCtx.regionId());
            }

            Long versionHint = IMConstant.AUTH_TYPE_FORM.equals(req.getAuthType())
                    ? formTokenVersionHint.get()
                    : null;
            LoginVo result = runTimed(watch, "issueTokens", () ->
                    buildLoginResult(auth, ctx.id(), ctx.ip(), versionHint));

            String preferredRegion = connectRegionResolver.resolve(request);
            runTimed(watch, "endpoints", () ->
                    applyConnectRouting(result, auth.getPrincipal().toString(), preferredRegion));

            logLoginTiming("success", req, auth.getPrincipal().toString(), watch, authTypeLabel, null);
            recordLoginMeter(meterSample, authTypeLabel, "success");
            return result;
        } catch (AuthenticationFailException ex) {
            logLoginTiming("failure", req, null, watch, authTypeLabel,
                    "code_" + ex.getResultCode().getCode());
            recordLoginMeter(meterSample, authTypeLabel, "failure");
            // 失败审计 + 喷洒特征采集（ctx 在 try 内，此处从 request 重解析 IP）
            String failIp = RequestContextUtil.resolveClientIp(request);
            String principalHash = LoginAnomalyDetector.principalHash(req.getPrincipal());
            loginAnomalyDetector.recordFailure(principalHash, failIp);
            loginAuditRecorder.failure(req.getPrincipal(), req.getAuthType(), failIp,
                    "code_" + ex.getResultCode().getCode());
            throw ex;
        } catch (RuntimeException ex) {
            logLoginTiming("error", req, null, watch, authTypeLabel, ex.getClass().getSimpleName());
            recordLoginMeter(meterSample, authTypeLabel, "error");
            throw ex;
        }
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

    static void awaitAll(CompletableFuture<?>... futures) {
        try {
            CompletableFuture.allOf(futures).join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw exception;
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
            log.info("登录完成: event=auth.login action=authenticate status=success authType={} principalLength={} userId={} costMs={} tasks=[{}]",
                    authTypeLabel, principalLen(req), userId, totalMs, breakdown);
        } else {
            log.warn("登录失败: event=auth.login action=authenticate status={} authType={} principalLength={} costMs={} tasks=[{}] reason={}",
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
            log.warn("认证失败: event=auth.login action=provider-authenticate status=failed authType={} code={}",
                    req.getAuthType(), ex.getResultCode().getCode());
            throw ex;
        } catch (Exception ex) {
            log.error("认证系统异常: event=auth.login action=provider-authenticate status=failed authType={} reason={}",
                    req.getAuthType(), ex.getMessage(), ex);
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

    // ==================== 登录安全（异地 / 换设备二次验证） ====================

    /**
     * 构造登录安全上下文：设备键取客户端指纹（稳定硬件标识）优先，缺省退化为 X-Device-Id
     * （老客户端不传指纹即向后兼容）；IP 归属解析失败（内网/未知段）时 regionId 为 null，跳过异地判断。
     */
    private LoginSecurityService.LoginContext buildSecurityContext(LoginDto req, String userId, IpDevice ctx) {
        String deviceKey = StringUtils.hasText(req.getDeviceFingerprint())
                ? req.getDeviceFingerprint().trim()
                : ctx.id();
        return new LoginSecurityService.LoginContext(
                userId, deviceKey, req.getDeviceName(), req.getDeviceType(), ctx.ip(), resolveRegionId(ctx.ip()));
    }

    /**
     * 解析 IP 的省级区划 ID。归一化到省级：跨市不算异地（通勤/出差高频，拦了全是误伤），跨省才触发。
     * ip2region 对内网/未收录段抛异常或返回非正值，一律视为不可判定（null → fail-open）。
     */
    private Integer resolveRegionId(String ip) {
        try {
            Integer areaId = IPUtils.getAreaId(ip);
            if (areaId == null || areaId <= 0) {
                return null;
            }
            Integer province = AreaUtils.getParentIdByType(areaId, AreaTypeEnum.PROVINCE);
            return (province != null && province > 0) ? province : areaId;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 登录二次验证：校验短信验证码并补签令牌（挑战流第二步）。
     *
     * <p>票据由 {@link LoginSecurityService} 在密码认证通过后签出，故此处<b>无需也不能</b>再走一次
     * 密码认证（客户端不重放密码）；验证码通过即代表「密码 + 手机」双因素完成，直接签发令牌，
     * 并按用户定向返回长连接端点。
     */
    @Override
    public LoginVo verifyLogin(LoginVerifyDto dto, HttpServletRequest request) {
        LoginSecurityService.LoginContext ctx =
                loginSecurityService.verifyAndConsume(dto.getTicket(), dto.getCode());
        // 令牌 meta 槽 deviceId 必须与 login()/refreshToken() 同口径（X-Device-Id 或 UA+IP 摘要），
        // 不能用 ctx.deviceKey()：其优先取客户端指纹，与刷新时按请求头解析出的槽位对不上 → 刷新恒 TOKEN_EXPIRED。
        String clientIp = RequestContextUtil.resolveClientIp(request);
        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        AuthTokenPair pair = authTokenService.issueTokens(ctx.userId(), deviceId, clientIp, null);
        LoginVo result = authTokenMapper.toLoginVo(Long.valueOf(ctx.userId()), pair);
        applyConnectRouting(result, ctx.userId(), connectRegionResolver.resolve(request));
        return result;
    }

    /** 登录二次验证：按票据发送短信验证码（客户端全程不接触明文手机号）。 */
    @Override
    public Boolean sendLoginVerifySms(String ticket) {
        return loginSecurityService.sendVerifySms(ticket);
    }

    // ==================== 连接端点 ====================

    /**
     * 快速返回连接端点（首次同步预热，已有缓存过期后异步刷新）。
     *
     * <p>缓存存的是<b>原始实例列表</b>(全体 broker),按用户定向在读侧进行:同一 uid 经
     * {@link ConnectEndpointDirector} 会合哈希恒得同一首选节点(定向),列表顺序即优先级,
     * {@code priority} 按序回填覆盖元数据静态值。首次发现失败时返回配置的公开兜底地址；
     * 已有缓存过期时继续使用旧视图并异步刷新，不阻塞登录主链路。
     */
    private List<ConnectEndpointVo> fetchEndpointsFast(String userId, String preferredRegion) {
        long ttlMs = Math.max(1L, connectEndpointCacheSeconds) * 1000L;
        long now = System.currentTimeMillis();
        EndpointCache current = endpointCache;
        if (current.expireAtMs <= now) {
            if (current.instances.isEmpty() && endpointRefreshing.compareAndSet(false, true)) {
                try {
                    List<ServiceInstance> fresh = loadEndpointsFromDiscovery();
                    endpointCache = current = new EndpointCache(fresh, now + ttlMs);
                } catch (Exception ex) {
                    log.warn("首次加载连接端点失败，使用运维兜底地址: event=auth.connect_endpoint action=warmup status=degraded reason={}",
                            ex.getMessage());
                } finally {
                    endpointRefreshing.set(false);
                }
            } else {
                triggerAsyncEndpointRefresh(ttlMs);
            }
        }
        List<ServiceInstance> directed = connectEndpointDirector.direct(
                current.instances, userId, org.slf4j.MDC.get("grayTag"), preferredRegion);
        List<ConnectEndpointVo> endpoints = new java.util.ArrayList<>(directed.size());
        for (int i = 0; i < directed.size(); i++) {
            ConnectEndpointVo endpoint = toEndpointMetadata(directed.get(i));
            if (isValidPublicWsEndpoint(endpoint.getEndpoint())) {
                endpoints.add(endpoint.setPriority(endpoints.size()));
            }
        }
        return endpoints;
    }

    private void applyConnectRouting(LoginVo result, String userId, String preferredRegion) {
        List<ConnectEndpointVo> endpoints = fetchEndpointsFast(userId, preferredRegion);
        LinkedHashSet<String> candidates = endpoints.stream()
                .map(ConnectEndpointVo::getEndpoint)
                .filter(this::isValidPublicWsEndpoint)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (isValidPublicWsEndpoint(fallbackWsEndpoint)) {
            candidates.add(fallbackWsEndpoint.trim());
        }
        if (candidates.isEmpty()) {
            throw new IllegalStateException("No public WebSocket endpoint is configured");
        }

        List<String> ordered = List.copyOf(candidates);
        String selectedRegion = endpoints.isEmpty() || !StringUtils.hasText(endpoints.get(0).getRegion())
                ? preferredRegion
                : endpoints.get(0).getRegion();
        result.setRegion(selectedRegion)
                .setWsEndpoint(ordered.get(0))
                .setWsFallbackEndpoints(ordered.subList(1, ordered.size()))
                // 客户端可见配置随登录下发（scope∈{CLIENT,BOTH}），平台专用配置绝不外泄
                .setClientConfig(clientConfigProvider.snapshot());
    }

    private boolean isValidPublicWsEndpoint(String endpoint) {
        if (!StringUtils.hasText(endpoint)) {
            return false;
        }
        try {
            URI uri = URI.create(endpoint.trim());
            return ("ws".equalsIgnoreCase(uri.getScheme()) || "wss".equalsIgnoreCase(uri.getScheme()))
                    && StringUtils.hasText(uri.getHost())
                    && uri.getUserInfo() == null
                    && uri.getRawQuery() == null
                    && uri.getFragment() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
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
                List<ServiceInstance> fresh = loadEndpointsFromDiscovery();
                endpointCache = new EndpointCache(fresh, now + ttlMs);
            } catch (Exception ex) {
                log.warn("刷新连接端点失败: event=auth.connect_endpoint action=refresh status=degraded reason={}",
                        ex.getMessage());
            } finally {
                endpointRefreshing.set(false);
            }
        });
    }

    /**
     * 从注册中心加载 im-connect 全量实例。
     *
     * <p>「每 broker 选代表 + 按用户定向排序 + 截断」移到读侧 {@link ConnectEndpointDirector}:
     * 缓存保留全量才能让会合哈希在节点视图一致的前提下对<b>每个用户</b>稳定定向;
     * 此前「随机取一 + 全局打乱」的全局缓存对所有用户返回同一份随机列表,无法定向。
     */
    private List<ServiceInstance> loadEndpointsFromDiscovery() {
        List<ServiceInstance> instances = discoveryClient.getInstances(ServiceNameConstants.SVC_IM_CONNECT);
        if (CollectionUtils.isEmpty(instances)) {
            return Collections.emptyList();
        }
        List<ServiceInstance> websocketInstances = instances.stream()
                .filter(instance -> "ws".equalsIgnoreCase(
                        instance.getMetadata().get(NacosMetadataConstants.NETTY)))
                .filter(instance -> isValidPublicWsEndpoint(
                        instance.getMetadata().get(NacosMetadataConstants.PUBLIC_WS_ENDPOINT)))
                .toList();
        return connectLoadSnapshotService.enrich(websocketInstances);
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
        log.debug("查询用户信息: event=auth.user action=info status=start userId={}", userId);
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
        // 路由表灰度：读 Hash 时用 HEXISTS 桶字段（miss 回退旧 String 键），否则用旧 String 键 hasKey。
        // bucket 由 uid 字符串 hashCode 计算，须与 im-connect 写侧一致，故用 String.valueOf(userId)。
        String uid = String.valueOf(userId);
        boolean online = routeReadMode.readsHash()
                ? redisCache.hExists(RouteKeys.bucketKey(uid), uid)
                || (routeReadMode.fallbackToString() && redisCache.hasKey(RouteKeys.legacyStringKey(uid)))
                : redisCache.hasKey(RouteKeys.legacyStringKey(uid));
        log.debug("在线状态检查: event=auth.user action=online-check status=success userId={} online={}",
                userId, online);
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
            log.warn("刷新令牌失败: event=auth.token action=refresh status=failed reason=missing_refresh_token");
            throw new AuthenticationFailException(ResultCode.AUTH_TOKEN_IS_NULL);
        }

        String clientIp = RequestContextUtil.resolveClientIp(request);
        String deviceId = RequestContextUtil.resolveDeviceId(request, clientIp);
        AuthTokenPair pair = authTokenService.refreshTokens(refreshToken, clientIp, deviceId);
        log.info("令牌刷新成功: event=auth.token action=refresh status=success deviceId={} clientIp={}",
                deviceId, clientIp);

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
        log.info("用户退出登录成功: event=auth.token action=logout status=success accessTokenPresent={} refreshTokenPresent={}",
                StringUtils.hasText(accessToken), StringUtils.hasText(refreshToken));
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

        log.info("密码修改成功: event=auth.user action=change-password status=success userId={}", userId);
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
        log.info("生成登录二维码: event=auth.qrcode action=generate status=start qrCodeId={}", qrCodeId);
        String redisKey = IMConstant.QRCODE_KEY_PREFIX + qrCodeId;
        String imageBase64 = generateQRImageBase64(redisKey);

        QRCode qr = QRCode.builder()
                .code(qrCodeId)
                .status(IMConstant.QRCODE_PENDING)
                .createdAt(System.currentTimeMillis())
                .build();
        if (!redisCache.setIfAbsent(redisKey, qr, 3, TimeUnit.MINUTES)) {
            log.warn("二维码重复生成被拒绝: event=auth.qrcode action=generate status=failed qrCodeId={} reason=duplicate",
                    qrCodeId);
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
        log.info("二维码扫码授权: event=auth.qrcode action=scan status=start qrCodeId={} userId={}", qrCodeId, userId);

        String redisKey = IMConstant.QRCODE_KEY_PREFIX + qrCodeId;
        QRCode qr = redisCache.get(redisKey);
        if (qr == null) {
            log.warn("二维码不存在或已过期: event=auth.qrcode action=scan status=failed qrCodeId={} reason=expired",
                    qrCodeId);
            return qrCodeMapper.toStatusVo(qrCodeId, IMConstant.QRCODE_EXPIRED);
        }
        if (!IMConstant.QRCODE_PENDING.equals(qr.getStatus())) {
            log.warn("二维码状态不允许扫码授权: event=auth.qrcode action=scan status=failed qrCodeId={} qrStatus={}",
                    qrCodeId, qr.getStatus());
            return qrCodeMapper.toStatusVo(qrCodeId, qr.getStatus());
        }

        qr.setStatus(IMConstant.QRCODE_AUTHORIZED)
                .setUserId(userId)
                .setScannedAt(System.currentTimeMillis());
        redisCache.set(redisKey, qr, 30, TimeUnit.SECONDS);

        log.info("二维码授权成功: event=auth.qrcode action=scan status=success qrCodeId={} userId={}", qrCodeId, userId);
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
            log.info("二维码临时密码已签发: event=auth.qrcode action=issue-temp-password status=success qrCodeId={}",
                    qrCodeId);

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
            log.error("短信发送异常: event=auth.sms action=send status=failed phone={} reason={}",
                    maskPhone(phone), e.getMessage(), e);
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
            log.error("二维码图片生成失败: event=auth.qrcode action=render status=failed contentLength={} reason={}",
                    content != null ? content.length() : 0, e.getMessage(), e);
            throw new AuthenticationFailException(ResultCode.AUTH_OPERATION_FAILED);
        }
    }

    private static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 7) {
            return "****";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    // ==================== 工具方法 ====================

    /**
     * 连接端点本地缓存条目（不可变，天然线程安全）
     */
    private record EndpointCache(List<ServiceInstance> instances, long expireAtMs) {
    }
}
