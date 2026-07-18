package com.xy.lucky.push.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.push.api.dto.PushDevicePageQuery;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceUnregisterCommand;

import java.util.List;

/**
 * 推送设备服务。
 *
 * <p>客户端注册、注销与后台查询都从这里进入；Controller 不直接访问
 * MyBatis Mapper，避免接口层混入业务查询细节。</p>
 */
public interface PushDeviceService {

    void register(PushDeviceRegisterCommand command);

    void unregister(PushDeviceUnregisterCommand command);

    IPage<PushDeviceVo> pageDevices(PushDevicePageQuery query);

    void invalidate(Long deviceId, String reason);

    List<PushDevicePo> listEnabledByUser(String userId);
}
