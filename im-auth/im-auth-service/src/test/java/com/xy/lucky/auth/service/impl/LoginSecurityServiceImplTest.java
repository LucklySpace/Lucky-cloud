package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.config.LoginSecurityProperties;
import com.xy.lucky.auth.repository.AuthAccountRepository;
import com.xy.lucky.auth.service.LoginSecurityService;
import com.xy.lucky.auth.service.LoginSecurityService.LoginContext;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 登录安全评估:首次建档放行 / 已知设备放行 / 新设备挑战 / 异地挑战 / 未绑手机号降级 / 验证码校验。
 */
class LoginSecurityServiceImplTest {

    private static final String UID = "10001";
    private static final String DEVICE_HASH_KEY = "im:auth:login:device:" + UID;
    private static final String REGION_HASH_KEY = "im:auth:login:region:" + UID;

    private LoginSecurityProperties properties;
    private StringRedisTemplate redis;
    private HashOperations<String, Object, Object> hashOps;
    private ValueOperations<String, String> valueOps;
    private AuthAccountRepository accountRepository;
    private SmsService smsService;
    private LoginSecurityServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        properties = new LoginSecurityProperties();
        properties.setVerifyNewDevice(true);
        properties.setVerifyNewRegion(true);
        redis = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        valueOps = mock(ValueOperations.class);
        lenient().when(redis.opsForHash()).thenReturn((HashOperations) hashOps);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        accountRepository = mock(AuthAccountRepository.class);
        smsService = mock(SmsService.class);
        // 测试内同步执行,record 立即生效
        service = new LoginSecurityServiceImpl(properties, redis, accountRepository, smsService, Runnable::run);
    }

    private LoginContext ctx(String deviceKey, Integer regionId) {
        return new LoginContext(UID, deviceKey, "Mac", "desktop", "1.2.3.4", regionId);
    }

    private void bindMobile(String mobile) {
        ImUserPo account = new ImUserPo();
        account.setMobile(mobile);
        when(accountRepository.findAccountById(Long.valueOf(UID))).thenReturn(account);
    }

    /** 首次登录(画像空):建档放行,不挑战。 */
    @Test
    void firstLoginBuildsProfileAndPasses() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of());
        assertThat(service.assess(ctx("dev-A", 2)).needVerify()).isFalse();
    }

    /** 已知设备 + 已知省份:放行。 */
    @Test
    void knownDeviceKnownRegionPasses() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of("dev-A", "{\"lastSeenAt\":1}"));
        when(hashOps.entries(REGION_HASH_KEY)).thenReturn(Map.of("2", "1"));
        assertThat(service.assess(ctx("dev-A", 2)).needVerify()).isFalse();
    }

    /** 新设备:挑战 NEW_DEVICE,返回掩码手机号与票据。 */
    @Test
    void newDeviceTriggersChallenge() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of("dev-A", "{\"lastSeenAt\":1}"));
        bindMobile("13800138000");

        LoginSecurityService.Assessment a = service.assess(ctx("dev-B", 2));

        assertThat(a.needVerify()).isTrue();
        assertThat(a.reason()).isEqualTo(LoginSecurityService.Reason.NEW_DEVICE);
        assertThat(a.ticket()).isNotBlank();
        assertThat(a.maskedMobile()).isEqualTo("138****8000");
    }

    /** 已知设备但陌生省份:挑战 NEW_REGION。 */
    @Test
    void knownDeviceNewRegionTriggersChallenge() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of("dev-A", "{\"lastSeenAt\":1}"));
        when(hashOps.entries(REGION_HASH_KEY)).thenReturn(Map.of("2", "1"));
        bindMobile("13800138000");

        LoginSecurityService.Assessment a = service.assess(ctx("dev-A", 31));

        assertThat(a.needVerify()).isTrue();
        assertThat(a.reason()).isEqualTo(LoginSecurityService.Reason.NEW_REGION);
    }

    /** IP 归属不可判定(regionId=null,内网):不触发异地。 */
    @Test
    void unresolvableRegionSkipsRegionCheck() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of("dev-A", "{\"lastSeenAt\":1}"));
        assertThat(service.assess(ctx("dev-A", null)).needVerify()).isFalse();
    }

    /** 新设备但未绑手机号:降级放行(不把用户锁在门外)。 */
    @Test
    void newDeviceWithoutMobileDegradesToPass() {
        when(hashOps.entries(DEVICE_HASH_KEY)).thenReturn(Map.of("dev-A", "{\"lastSeenAt\":1}"));
        when(accountRepository.findAccountById(Long.valueOf(UID))).thenReturn(new ImUserPo());
        assertThat(service.assess(ctx("dev-B", 2)).needVerify()).isFalse();
    }

    /** 风控挑战(RISK_CONTROL)但未绑手机号:无法完成挑战即拒绝(与 sms 分支同码 AUTH_RATE_LIMITED),不降级放行。 */
    @Test
    void riskControlChallengeWithoutMobileIsRejected() {
        when(accountRepository.findAccountById(Long.valueOf(UID))).thenReturn(new ImUserPo());
        assertThatThrownBy(() -> service.challenge(ctx("dev-B", 2), LoginSecurityService.Reason.RISK_CONTROL))
                .isInstanceOf(AuthenticationFailException.class)
                .extracting(e -> ((AuthenticationFailException) e).getResultCode())
                .isEqualTo(ResultCode.AUTH_RATE_LIMITED);
    }

    /** 风控挑战且已绑手机号:正常签票据。 */
    @Test
    void riskControlChallengeWithMobileIssuesTicket() {
        bindMobile("13800138000");
        LoginSecurityService.Assessment a = service.challenge(ctx("dev-B", 2), LoginSecurityService.Reason.RISK_CONTROL);
        assertThat(a.needVerify()).isTrue();
        assertThat(a.reason()).isEqualTo(LoginSecurityService.Reason.RISK_CONTROL);
        assertThat(a.ticket()).isNotBlank();
    }

    /** NEW_DEVICE / NEW_REGION 未绑手机号仍保持降级放行(画像增强项,不锁门)。 */
    @Test
    void newRegionChallengeWithoutMobileStillDegradesToPass() {
        when(accountRepository.findAccountById(Long.valueOf(UID))).thenReturn(new ImUserPo());
        assertThat(service.challenge(ctx("dev-A", 31), LoginSecurityService.Reason.NEW_REGION).needVerify()).isFalse();
    }

    /** 总开关关闭:完全不评估。 */
    @Test
    void disabledSkipsAssessment() {
        properties.setEnabled(false);
        assertThat(service.assess(ctx("dev-B", 2)).needVerify()).isFalse();
    }

    /** 验证码正确:消费票据,返回登录上下文。 */
    @Test
    void verifyConsumesTicketOnSuccess() {
        when(valueOps.get(startsWith("im:auth:login:ticket:"))).thenReturn(
                "{\"userId\":\"10001\",\"deviceKey\":\"dev-B\",\"clientIp\":\"1.2.3.4\",\"mobile\":\"13800138000\",\"reason\":\"NEW_DEVICE\"}");
        when(smsService.verifyAndConsume(eq("13800138000"), eq("123456"), anyString(), anyString()))
                .thenReturn(SmsService.VerifyResult.OK);

        LoginContext ctx = service.verifyAndConsume("t1", "123456");

        assertThat(ctx.userId()).isEqualTo(UID);
        assertThat(ctx.deviceKey()).isEqualTo("dev-B");
    }

    /** 票据不存在/过期:AUTH_VERIFY_TICKET_INVALID。 */
    @Test
    void invalidTicketRejected() {
        when(valueOps.get(anyString())).thenReturn(null);
        assertThatThrownBy(() -> service.verifyAndConsume("nope", "123456"))
                .isInstanceOf(AuthenticationFailException.class);
    }

    /** 验证码错误:拒绝且不消费票据。 */
    @Test
    void wrongCodeRejected() {
        when(valueOps.get(startsWith("im:auth:login:ticket:"))).thenReturn(
                "{\"userId\":\"10001\",\"deviceKey\":\"dev-B\",\"clientIp\":\"1.2.3.4\",\"mobile\":\"13800138000\",\"reason\":\"NEW_DEVICE\"}");
        when(smsService.verifyAndConsume(any(), any(), any(), any()))
                .thenReturn(SmsService.VerifyResult.WRONG_CODE);
        assertThatThrownBy(() -> service.verifyAndConsume("t1", "000000"))
                .isInstanceOf(AuthenticationFailException.class);
    }

    @Test
    void maskMobileFormats() {
        assertThat(LoginSecurityServiceImpl.maskMobile("13800138000")).isEqualTo("138****8000");
        assertThat(LoginSecurityServiceImpl.maskMobile("123")).isEqualTo("****");
    }
}
