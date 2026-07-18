package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.device.DeviceLogoutDto;
import com.xy.lucky.business.api.vo.device.OnlineDeviceListVo;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


@ExtendWith(MockitoExtension.class)
class DeviceServiceImplTest {

    @Mock
    private MessageDubboService messageDubboService;

    private DeviceServiceImpl deviceService;

    @BeforeEach
    void setUp() {
        deviceService = new DeviceServiceImpl();
        ReflectionTestUtils.setField(deviceService, "messageDubboService", messageDubboService);
    }

    @Test
    void listShouldMapOnlineDevicesAndKeepOrder() {
        when(messageDubboService.queryOnlineDevices("1", "mac")).thenReturn(List.of(
                new IMOnlineDevice("DESKTOP", "mac", 200L, true),
                new IMOnlineDevice("MOBILE", "android", 100L, false)));

        OnlineDeviceListVo result = deviceService.listOnlineDevices(1L, "mac");

        assertThat(result.getDevices()).hasSize(2);
        assertThat(result.getDevices().get(0).getDeviceType()).isEqualTo("mac");
        assertThat(result.getDevices().get(0).getCurrent()).isTrue();
        assertThat(result.getDevices().get(1).getDeviceGroup()).isEqualTo("MOBILE");
        assertThat(result.getDevices().get(1).getCurrent()).isFalse();
    }

    /** 不在线时返回空数组而非 null——客户端直接渲染，不必再判空。 */
    @Test
    void listShouldReturnEmptyWhenOffline() {
        when(messageDubboService.queryOnlineDevices(any(), any())).thenReturn(null);
        assertThat(deviceService.listOnlineDevices(1L, "mac").getDevices()).isEmpty();
    }

    @Test
    void listShouldReturnEmptyWithoutUserId() {
        assertThat(deviceService.listOnlineDevices(null, "mac").getDevices()).isEmpty();
    }

    /** 踢下线必须按「当前登录者 + 目标设备类型」下达，不能踢别人的设备。 */
    @Test
    void logoutShouldForceLogoutOwnDeviceOnly() {
        DeviceLogoutDto request = new DeviceLogoutDto();
        request.setUserId(1L);
        request.setDeviceType("mac");

        assertThat(deviceService.logoutDevice(request).isSuccess()).isTrue();

        verify(messageDubboService).forceLogoutDevice(eq("1"), eq("mac"));
    }
}
