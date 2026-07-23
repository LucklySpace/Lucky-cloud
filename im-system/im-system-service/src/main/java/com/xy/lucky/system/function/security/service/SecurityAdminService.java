package com.xy.lucky.system.function.security.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.security.domain.ImFriendBlacklistPo;
import com.xy.lucky.system.function.security.domain.ImUserDevicePo;
import com.xy.lucky.system.function.security.dto.BlacklistQuery;
import com.xy.lucky.system.function.security.dto.UserDeviceQuery;
import com.xy.lucky.system.function.security.mapper.ImFriendBlacklistAdminMapper;
import com.xy.lucky.system.function.security.mapper.ImUserDeviceAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SecurityAdminService {

    private final ImUserDeviceAdminMapper deviceMapper;
    private final ImFriendBlacklistAdminMapper blacklistMapper;

    public Page<ImUserDevicePo> pageDevices(UserDeviceQuery query) {
        QueryWrapper<ImUserDevicePo> wrapper = new QueryWrapper<ImUserDevicePo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.deviceId() != null, "device_id", query.deviceId())
                .eq(query.deviceType() != null, "device_type", query.deviceType())
                .eq(query.status() != null, "status", query.status())
                .eq(StringUtils.hasText(query.appVersion()), "app_version", query.appVersion())
                .eq(StringUtils.hasText(query.lastIp()), "last_ip", query.lastIp())
                .orderByDesc("last_active_time");
        return AdminPageSupport.page(deviceMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteDevice(Long deviceId) {
        return deviceMapper.deleteById(deviceId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteDevices(List<Long> deviceIds) {
        return deviceMapper.deleteBatchIds(deviceIds) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateDeviceStatus(ImUserDevicePo request) {
        if (request.getDeviceId() == null || request.getStatus() == null) {
            throw new IllegalArgumentException("设备ID和状态不能为空");
        }
        ImUserDevicePo po = deviceMapper.selectById(request.getDeviceId());
        if (po == null) {
            throw new IllegalArgumentException("登录设备不存在");
        }
        po.setStatus(request.getStatus());
        return deviceMapper.updateById(po) > 0;
    }

    public Page<ImFriendBlacklistPo> pageBlacklist(BlacklistQuery query) {
        QueryWrapper<ImFriendBlacklistPo> wrapper = new QueryWrapper<ImFriendBlacklistPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.targetId() != null, "target_id", query.targetId())
                .eq(query.blackSource() != null, "black_source", query.blackSource());
        if (Boolean.TRUE.equals(query.activeOnly())) {
            wrapper.and(q -> q.isNull("black_until").or().gt("black_until", LocalDateTime.now()));
        }
        wrapper.orderByDesc("create_time");
        return AdminPageSupport.page(blacklistMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteBlacklist(Long id) {
        return blacklistMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteBlacklist(List<Long> ids) {
        return blacklistMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveBlacklist(ImFriendBlacklistPo request) {
        if (request.getUserId() == null || request.getTargetId() == null) {
            throw new IllegalArgumentException("用户ID和拉黑对象不能为空");
        }
        if (request.getBlackSource() == null) {
            request.setBlackSource((short) 2);
        }
        return request.getId() == null ? blacklistMapper.insert(request) > 0 : blacklistMapper.updateById(request) > 0;
    }
}
