package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.api.dto.LoginVerifyDto;
import com.xy.lucky.auth.api.vo.LoginVo;
import com.xy.lucky.auth.domain.mapper.AuthTokenMapper;
import com.xy.lucky.auth.service.AuthTokenService;
import com.xy.lucky.auth.service.LoginSecurityService;
import com.xy.lucky.auth.utils.RequestContextUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 二次验证补签令牌时写入的 meta 槽 deviceId 必须与 {@code refreshToken()} 读槽口径一致
 * （{@code RequestContextUtil.resolveDeviceId(request, ip)}），否则挑战流登录的端刷新恒报 TOKEN_EXPIRED。
 * 旧实现用票据里的 deviceKey（客户端指纹优先），与刷新时按请求头解析出的槽位对不上。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceVerifyLoginDeviceSlotTest {

    private static final String UID = "10001";
    private static final String FINGERPRINT = "fingerprint-abc";
    private static final String CLIENT_IP = "9.9.9.9";

    @Mock
    private AuthTokenService authTokenService;
    @Mock
    private LoginSecurityService loginSecurityService;
    @Mock
    private AuthTokenMapper authTokenMapper;
    @Mock
    private ConnectRegionResolver connectRegionResolver;
    @Mock
    private ConnectEndpointDirector connectEndpointDirector;
    @Mock
    private ClientConfigProvider clientConfigProvider;
    @Mock
    private DiscoveryClient discoveryClient;

    @InjectMocks
    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "fallbackWsEndpoint", "ws://localhost:9191/im");
        when(loginSecurityService.verifyAndConsume(anyString(), anyString())).thenReturn(
                new LoginSecurityService.LoginContext(UID, FINGERPRINT, "Mac", "desktop", "1.2.3.4", 2));
        when(authTokenMapper.toLoginVo(any(), any())).thenReturn(new LoginVo());
        when(authTokenService.resolveRefreshToken(any())).thenReturn(Optional.of("rt"));
    }

    private static MockHttpServletRequest request(String deviceIdHeader) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(CLIENT_IP);
        req.addHeader("User-Agent", "LuckyClient/1.0");
        if (deviceIdHeader != null) {
            req.addHeader("X-Device-Id", deviceIdHeader);
        }
        return req;
    }

    private void assertSameSlotAsRefresh(MockHttpServletRequest req) {
        String expected = RequestContextUtil.resolveDeviceId(req, CLIENT_IP);

        service.verifyLogin(new LoginVerifyDto("ticket-1", "123456"), req);
        ArgumentCaptor<String> issuedDevice = ArgumentCaptor.forClass(String.class);
        verify(authTokenService).issueTokens(eq(UID), issuedDevice.capture(), eq(CLIENT_IP), isNull());

        service.refreshToken(req);
        ArgumentCaptor<String> refreshDevice = ArgumentCaptor.forClass(String.class);
        verify(authTokenService).refreshTokens(eq("rt"), eq(CLIENT_IP), refreshDevice.capture());

        assertThat(issuedDevice.getValue()).isEqualTo(expected).isEqualTo(refreshDevice.getValue());
        assertThat(issuedDevice.getValue()).isNotEqualTo(FINGERPRINT);
    }

    /** 带 X-Device-Id：两侧都用请求头值，而非票据里的指纹。 */
    @Test
    void verifyLoginUsesHeaderDeviceIdLikeRefresh() {
        assertSameSlotAsRefresh(request("device-header-1"));
    }

    /** 无 X-Device-Id：两侧都退化为 UA+IP 摘要，且 IP 取自本次请求。 */
    @Test
    void verifyLoginUsesUaIpDigestLikeRefreshWhenNoHeader() {
        assertSameSlotAsRefresh(request(null));
    }
}
