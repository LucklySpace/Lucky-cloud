package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.api.vo.SliderCaptchaChallengeVo;
import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.crypto.CryptoProperties;
import com.xy.lucky.security.exception.AuthenticationFailException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.commons.codec.binary.Hex;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SliderCaptchaServiceImplTest {

    private StringRedisTemplate redisTemplate;
    private HashOperations<String, Object, Object> hashOperations;
    private SliderCaptchaServiceImpl service;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);

        CryptoProperties cryptoProperties = new CryptoProperties();
        cryptoProperties.getSign().setSecret("unit-test-secret");

        SmsCodeProperties properties = new SmsCodeProperties();
        properties.getSliderCaptcha().setTtl(Duration.ofMinutes(2));

        service = new SliderCaptchaServiceImpl(redisTemplate, cryptoProperties, properties);
    }

    @Test
    void issueStoresBoundOneTimeChallenge() {
        SliderCaptchaChallengeVo challenge = service.issue("13545878589", "127.0.0.1", "device-a");

        assertThat(challenge.getChallengeId()).isNotBlank();
        assertThat(challenge.getToken()).isNotBlank();
        assertThat(challenge.getExpireAt()).isGreaterThan(System.currentTimeMillis());
        verify(hashOperations).putAll(anyString(), any(Map.class));
        verify(redisTemplate).expire(anyString(), eq(Duration.ofMinutes(2)));
    }

    @Test
    void verifyAndConsumePassesWhenRedisScriptConsumesToken() {
        when(redisTemplate.execute(any(RedisScript.class), any(List.class), any(Object[].class))).thenReturn(1L);
        String track = "0,0,0;50,1,120;120,0,320;188,0,500";
        String signature = sign("token", "challenge|13545878589|188|500|" + track);

        assertThatCode(() -> service.verifyAndConsume("challenge", "token", "13545878589", "127.0.0.1", "device-a",
                500, 188, track, signature))
                .doesNotThrowAnyException();
    }

    @Test
    void verifyAndConsumeRejectsInvalidOrReplayedToken() {
        when(redisTemplate.execute(any(RedisScript.class), any(List.class), any(Object[].class))).thenReturn(0L);
        String track = "0,0,0;50,1,120;120,0,320;188,0,500";
        String signature = sign("bad-token", "challenge|13545878589|188|500|" + track);

        assertThatThrownBy(() -> service.verifyAndConsume("challenge", "bad-token", "13545878589", "127.0.0.1", "device-a",
                500, 188, track, signature))
                .isInstanceOf(AuthenticationFailException.class);
    }

    @Test
    void verifyAndConsumeRejectsInvalidTrackSignature() {
        String track = "0,0,0;188,0,500";

        assertThatThrownBy(() -> service.verifyAndConsume("challenge", "token", "13545878589", "127.0.0.1", "device-a",
                500, 188, track, "bad-signature"))
                .isInstanceOf(AuthenticationFailException.class);
    }

    @Test
    void verifyAndConsumeRejectsTooFastTrack() {
        String track = "0,0,0;60,0,40;120,0,80;188,0,120";
        String signature = sign("token", "challenge|13545878589|188|120|" + track);

        assertThatThrownBy(() -> service.verifyAndConsume("challenge", "token", "13545878589", "127.0.0.1", "device-a",
                120, 188, track, signature))
                .isInstanceOf(AuthenticationFailException.class);
    }

    @Test
    void disabledCaptchaBypassesRedisValidation() {
        SmsCodeProperties properties = new SmsCodeProperties();
        properties.getSliderCaptcha().setEnabled(false);
        CryptoProperties cryptoProperties = new CryptoProperties();
        cryptoProperties.getSign().setSecret("unit-test-secret");
        SliderCaptchaServiceImpl disabled = new SliderCaptchaServiceImpl(redisTemplate, cryptoProperties, properties);

        assertThatCode(() -> disabled.verifyAndConsume("", "", "13545878589", "127.0.0.1", "device-a",
                0, 0, "", ""))
                .doesNotThrowAnyException();
    }

    private String sign(String token, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Hex.encodeHexString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
