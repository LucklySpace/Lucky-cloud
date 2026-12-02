package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.core.utils.StringUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 在线路由值的<b>集中解码</b>：所有读 Redis 路由值（{@code im:route:*} field / 旧 {@code im:user:*}）的点都走这里。
 *
 * <p>线格式经历过一次瘦身：旧记录是完整的 {@link IMRegisterUser}
 * （{@code ["com.xy.lucky.core.model.IMRegisterUser",{...}]}），新记录是 slim 的 {@link IMRouteValue}。
 * 两者由同一套类型化 Jackson（WRAPPER_ARRAY）写出，类型 id 互不兼容——直接按新类型解析旧记录会因
 * {@code InvalidTypeId} 失败并返回 null，若读点把 null 当「无记录」，就会在登录时把他端 driver 整份覆盖掉、
 * 在清理时把残留记录原样保留。故解码顺序：先新格式，失败再按旧格式解析并映射（drivers 逐项转 slim
 * {@link IMRouteValue.Driver}，用户级 brokerId 保留），仍失败返回 {@link Optional#empty()}，由调用方按各自
 * 语义显式处理「不可解析」（登录侧 WARN 后按新建覆盖；清理侧 WARN 后删除该记录）。
 */
public final class RouteValueCodec {

    private RouteValueCodec() {
    }

    /**
     * @return 解析出的路由值（drivers 保证非 null 且可变）；空串/null/两种格式都解析不了 → empty
     */
    public static Optional<IMRouteValue> decode(String json) {
        if (!StringUtils.hasText(json)) {
            return Optional.empty();
        }
        Optional<IMRouteValue> slim = JacksonUtil.tryParseObject(json, IMRouteValue.class);
        if (slim.isPresent()) {
            return slim.map(RouteValueCodec::withMutableDrivers);
        }
        return JacksonUtil.tryParseObject(json, IMRegisterUser.class).map(RouteValueCodec::fromLegacy);
    }

    /** 旧线格式 {@link IMRegisterUser} → slim {@link IMRouteValue}：drivers 逐项转换、用户级 brokerId 保留。 */
    static IMRouteValue fromLegacy(IMRegisterUser legacy) {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        if (legacy.getDrivers() != null) {
            legacy.getDrivers().forEach((group, driver) -> {
                if (driver != null) {
                    drivers.put(group, new IMRouteValue.Driver(driver.deviceType(), driver.brokerId(), driver.loginTime()));
                }
            });
        }
        return new IMRouteValue().setBrokerId(legacy.getBrokerId()).setDrivers(drivers);
    }

    /** 反序列化出的 Map 可能是不可变实现（写方若用 Map.of 会连类型一起写进去），统一拷成 HashMap 保证可合并。 */
    private static IMRouteValue withMutableDrivers(IMRouteValue value) {
        value.setDrivers(value.getDrivers() == null ? new HashMap<>() : new HashMap<>(value.getDrivers()));
        return value;
    }
}
