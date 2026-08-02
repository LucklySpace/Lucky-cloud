package com.xy.lucky.system.function.rbac.service;

import com.xy.lucky.system.function.rbac.dto.LoginDeviceSnapshot;
import com.xy.lucky.system.function.rbac.mapper.SysLoginDeviceMapper;
import com.xy.lucky.system.function.rbac.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthLoginDeviceService {

    private final SysUserMapper userMapper;
    private final SysLoginDeviceMapper loginDeviceMapper;

    @Async("authAuditExecutor")
    @Transactional(transactionManager = "systemTransactionManager", propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(LoginDeviceSnapshot snapshot) {
        try {
            userMapper.updateLastLogin(snapshot.userId(), snapshot.loginAt(), snapshot.clientIp());
            loginDeviceMapper.upsert(snapshot);
        } catch (Exception e) {
            log.warn("记录后台登录设备失败: event=system.auth-device action=record-login status=degraded userId={} ip={} deviceType={} reason={}",
                    snapshot.userId(), snapshot.clientIp(), snapshot.deviceType(), e.getMessage(), e);
        }
    }
}
