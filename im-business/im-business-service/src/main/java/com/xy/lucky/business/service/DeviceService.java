package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.device.DeviceLogoutDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.device.OnlineDeviceListVo;

/**
 * 「已登录设备」——查询本人此刻在线的端，并可将某一端踢下线。
 */
public interface DeviceService {

    /**
     * 查询本人在线设备。
     *
     * @param userId        当前用户
     * @param currentDevice 发起请求这一端的 deviceType，用于标记「本机」；可为空
     */
    OnlineDeviceListVo listOnlineDevices(Long userId, String currentDevice);

    /**
     * 将本人某一端踢下线。只能踢自己的设备。
     */
    BooleanResultVo logoutDevice(DeviceLogoutDto request);
}
