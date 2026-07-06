package com.xy.lucky.auth.security.provider;

import com.xy.lucky.auth.domain.model.QRCode;
import com.xy.lucky.auth.security.helper.AuthUserCacheHelper;
import com.xy.lucky.auth.security.token.QrScanAuthenticationToken;
import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.constants.IMConstant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QrScanAuthenticationProviderTest {

    @Mock
    private AuthUserCacheHelper authUserCacheHelper;
    @Mock
    private RedisCache redisCache;

    @Test
    void authenticateShouldConsumeQrCodeOnce() {
        QrScanAuthenticationProvider provider = new QrScanAuthenticationProvider(authUserCacheHelper, redisCache);
        QRCode qrCode = QRCode.builder()
                .code("qr-1")
                .status(IMConstant.QRCODE_AUTHORIZED)
                .userId("100")
                .password("123456")
                .build();
        when(redisCache.take(IMConstant.QRCODE_KEY_PREFIX + "qr-1")).thenReturn(qrCode);
        when(authUserCacheHelper.requirePresentByUserId("100"))
                .thenReturn(new AuthUserCacheHelper.AuthUserSnapshot(100L, "pwd", "13800000000"));

        Authentication auth = provider.authenticate(new QrScanAuthenticationToken("qr-1", "123456"));

        assertThat(auth.getPrincipal()).isEqualTo(100L);
        verify(redisCache).take(IMConstant.QRCODE_KEY_PREFIX + "qr-1");
    }
}
