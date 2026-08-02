package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.device.DeviceLogoutDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.device.OnlineDeviceListVo;
import com.xy.lucky.business.api.vo.device.OnlineDeviceVo;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.service.DeviceService;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * 已登录设备。
 *
 * <p>设备清单不落库：唯一事实源是 connect 层写入 Redis 的在线注册表（im-message 侧读取），
 * 表达的是「此刻还连着的端」。{@code im_user_device} 表虽有结构，但目前只有后台管理模块读写、
 * 业务侧无写入点，不能当作在线设备的来源。
 */
@Slf4j
@Service
public class DeviceServiceImpl implements DeviceService {

    @DubboReference
    private MessageDubboService messageDubboService;

    @Override
    public OnlineDeviceListVo listOnlineDevices(Long userId, String currentDevice) {
        if (userId == null) {
            return OnlineDeviceListVo.empty();
        }
        List<IMOnlineDevice> devices = Optional
                .ofNullable(messageDubboService.queryOnlineDevices(String.valueOf(userId), currentDevice))
                .orElseGet(List::of);
        log.debug("在线设备查询完成: event=business.device action=list-online status=success userId={} currentDevice={} deviceCount={}",
                userId, currentDevice, devices.size());
        return new OnlineDeviceListVo(devices.stream()
                .filter(java.util.Objects::nonNull)
                .map(d -> new OnlineDeviceVo()
                        .setDeviceGroup(d.deviceGroup())
                        .setDeviceType(d.deviceType())
                        .setLoginTime(d.loginTime())
                        .setCurrent(d.current()))
                .toList());
    }

    @Override
    public BooleanResultVo logoutDevice(DeviceLogoutDto request) {
        // deviceType 必填：为空时下游 forceLogoutDevice 的行为不确定（可能踢全部端或 no-op），须挡在入口
        if (!StringUtils.hasText(request.getDeviceType())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "设备类型不能为空");
        }
        // 只踢自己的设备：userId 由网关注入的当前登录者决定，客户端传什么都越不过这一层
        messageDubboService.forceLogoutDevice(String.valueOf(request.getUserId()), request.getDeviceType());
        log.info("设备强制退出成功: event=business.device action=force-logout status=success userId={} deviceType={}",
                request.getUserId(), request.getDeviceType());
        return new BooleanResultVo(true);
    }
}
