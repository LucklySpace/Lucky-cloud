package com.xy.lucky.system.function.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.rbac.dto.LoginDeviceSnapshot;
import com.xy.lucky.system.function.rbac.domain.SysLoginDevicePo;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysLoginDeviceMapper extends BaseMapper<SysLoginDevicePo> {

    @Insert("""
            INSERT INTO sys_login_device (
                user_id, device_key, device_fingerprint, device_type, os_name, browser_name,
                client_ip, user_agent, first_login_at, last_login_at, login_count
            )
            VALUES (
                #{item.userId}, #{item.deviceKey}, #{item.deviceFingerprint}, #{item.deviceType}, #{item.osName}, #{item.browserName},
                #{item.clientIp}, #{item.userAgent}, #{item.loginAt}, #{item.loginAt}, 1
            )
            ON CONFLICT (user_id, device_fingerprint) DO UPDATE SET
                device_key = EXCLUDED.device_key,
                device_type = EXCLUDED.device_type,
                os_name = EXCLUDED.os_name,
                browser_name = EXCLUDED.browser_name,
                client_ip = EXCLUDED.client_ip,
                user_agent = EXCLUDED.user_agent,
                last_login_at = EXCLUDED.last_login_at,
                login_count = sys_login_device.login_count + 1,
                updated_at = NOW()
            """)
    void upsert(@Param("item") LoginDeviceSnapshot item);
}
