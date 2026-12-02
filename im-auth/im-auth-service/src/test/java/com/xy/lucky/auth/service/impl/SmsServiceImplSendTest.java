package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.auth.risk.AuthRiskGuard;
import com.xy.lucky.auth.service.RateLimitService;
import com.xy.lucky.auth.sms.SmsDeliveryException;
import com.xy.lucky.auth.sms.SmsDeliveryGateway;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.security.exception.AuthenticationFailException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录发码受理链:限流 → 风控 → 先存码 → 委托通知中心;未受理则删码并转 AUTH_SMS_ERROR。
 */
class SmsServiceImplSendTest {

    private RateLimitService rateLimitService;
    private AuthRiskGuard riskGuard;
    private StringRedisTemplate redis;
    private HashOperations<String, Object, Object> hashOps;
    private SmsDeliveryGateway gateway;
    private SmsServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        rateLimitService = mock(RateLimitService.class);
        riskGuard = mock(AuthRiskGuard.class);
        redis = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashOps);
        gateway = mock(SmsDeliveryGateway.class);
        CryptoProperties crypto = new CryptoProperties();
        crypto.getSign().setSecret("unit-test-secret");
        SmsCodeProperties props = new SmsCodeProperties();
        props.setTtl(Duration.ofMinutes(5));
        service = new SmsServiceImpl(rateLimitService, riskGuard, redis, crypto, props, gateway);
    }

    @Test
    void acceptsAfterRateLimitRiskAndStoresCodeBeforeDelegating() throws Exception {
        when(gateway.deliverCode(any(), any(), any(), any(), any())).thenReturn("auth:sms:req-1");

        assertThat(service.sendMessage("13800138000", "10.0.0.1", "dev-1")).isTrue();

        InOrder order = inOrder(rateLimitService, riskGuard, hashOps, gateway);
        order.verify(rateLimitService).allowSmsSend("13800138000", "10.0.0.1", "dev-1");
        order.verify(riskGuard).checkSms("13800138000", "dev-1", "10.0.0.1");
        order.verify(hashOps).putAll(startsWith(IMConstant.SMS_KEY_PREFIX), anyMap());
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        order.verify(gateway).deliverCode(eq("13800138000"), code.capture(), eq(Duration.ofMinutes(5)),
                eq("dev-1"), eq("10.0.0.1"));
        assertThat(code.getValue()).matches("\\d{6}");
        // 存的是 HMAC 而非明文码
        ArgumentCaptor<Map<String, String>> stored = ArgumentCaptor.forClass(Map.class);
        verify(hashOps).putAll(anyString(), stored.capture());
        assertThat(stored.getValue().get("h")).isNotEqualTo(code.getValue()).hasSize(64);
        verify(redis, never()).delete(anyString());
    }

    @Test
    void deliveryRejectionDeletesCodeAndMapsToSmsError() throws Exception {
        when(gateway.deliverCode(any(), any(), any(), any(), any()))
                .thenThrow(new SmsDeliveryException("通知中心未受理"));

        assertThatThrownBy(() -> service.sendMessage("13800138000", "10.0.0.1", "dev-1"))
                .isInstanceOfSatisfying(AuthenticationFailException.class,
                        e -> assertThat(e.getMessage()).isEqualTo(ResultCode.AUTH_SMS_ERROR.getMessage()));

        verify(hashOps).putAll(startsWith(IMConstant.SMS_KEY_PREFIX), anyMap());
        verify(redis).delete(startsWith(IMConstant.SMS_KEY_PREFIX));
    }

    @Test
    void rateLimitRejectionShortCircuitsBeforeStoringOrDelegating() throws Exception {
        doThrow(new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED))
                .when(rateLimitService).allowSmsSend(any(), any(), any());

        assertThatThrownBy(() -> service.sendMessage("13800138000", "10.0.0.1", "dev-1"))
                .isInstanceOf(AuthenticationFailException.class);

        verify(riskGuard, never()).checkSms(any(), any(), any());
        verify(hashOps, never()).putAll(anyString(), anyMap());
        verify(gateway, never()).deliverCode(any(), any(), any(), any(), any());
    }
}
