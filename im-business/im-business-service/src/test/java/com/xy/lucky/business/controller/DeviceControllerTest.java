package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.device.DeviceLogoutDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.device.OnlineDeviceListVo;
import com.xy.lucky.business.service.DeviceService;
import com.xy.lucky.business.web.CurrentUserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.Executor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 已登录设备接口 {@link DeviceController}（WebFlux）。
 * 重点验证 {@code @CurrentUserId} 注入（只能看/踢自己的设备，杜绝越权窥探他人在线端）。
 */
class DeviceControllerTest {

    private DeviceService deviceService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        deviceService = mock(DeviceService.class);
        Executor direct = Runnable::run;
        DeviceController controller = new DeviceController(deviceService, direct);
        client = WebTestClient.bindToController(controller)
                .argumentResolvers(cfg -> cfg.addCustomResolver(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(CurrentUserId.class);
                    }

                    @Override
                    public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                                        ServerWebExchange exchange) {
                        return Mono.just(1001L);
                    }
                }))
                .build();
    }

    @Test
    void listShouldDelegateWithResolvedUserId() {
        when(deviceService.listOnlineDevices(eq(1001L), any())).thenReturn(mock(OnlineDeviceListVo.class));

        client.get().uri("/api/v1/device/list?deviceType=android")
                .exchange()
                .expectStatus().isOk();

        verify(deviceService).listOnlineDevices(eq(1001L), eq("android"));
    }

    @Test
    void logoutShouldInjectResolvedUserIdIntoTarget() {
        when(deviceService.logoutDevice(any(DeviceLogoutDto.class))).thenReturn(mock(BooleanResultVo.class));

        client.post().uri("/api/v1/device/logout")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 9999, "deviceType": "ios" }
                        """)
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<DeviceLogoutDto> captor = ArgumentCaptor.forClass(DeviceLogoutDto.class);
        verify(deviceService).logoutDevice(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getUserId()).isEqualTo(1001L);
    }

    @Test
    void logoutShouldRejectBlankDeviceType() {
        client.post().uri("/api/v1/device/logout")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        { "userId": 9999, "deviceType": "" }
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }
}
