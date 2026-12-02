package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMRouteValue;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RouteValueCodec} 新旧线格式回退解析：slim {@link IMRouteValue} 直读；旧 {@link IMRegisterUser}
 * 记录映射为 slim（drivers 逐项转、brokerId 保留）；垃圾串/空串 → empty，绝不抛异常。
 */
class RouteValueCodecTest {

    /** 忠实复刻灰度前 Redis 里的旧记录：类型 id 是 IMRegisterUser，driver 还带 deviceId。 */
    private static final String LEGACY_JSON = "[\"com.xy.lucky.core.model.IMRegisterUser\",{"
            + "\"userId\":\"10001\",\"token\":null,\"brokerId\":\"broker-2\","
            + "\"drivers\":[\"java.util.HashMap\",{"
            + "\"MOBILE\":[\"com.xy.lucky.core.model.IMRegisterUser$Driver\","
            + "{\"deviceId\":\"req-1\",\"deviceType\":\"android\",\"brokerId\":\"broker-1\",\"loginTime\":\"1752000000000\"}],"
            + "\"DESKTOP\":[\"com.xy.lucky.core.model.IMRegisterUser$Driver\","
            + "{\"deviceId\":\"req-2\",\"deviceType\":\"mac\",\"brokerId\":\"broker-2\",\"loginTime\":null}]"
            + "}]}]";

    @Test
    void decodesSlimFormatDirectly() {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        drivers.put("WEB", new IMRouteValue.Driver("web", "b1", "1"));
        String json = JacksonUtil.toJSONString(new IMRouteValue().setBrokerId("b1").setDrivers(drivers));

        Optional<IMRouteValue> decoded = RouteValueCodec.decode(json);

        assertThat(decoded).isPresent();
        assertThat(decoded.get().getDrivers().get("WEB").deviceType()).isEqualTo("web");
        assertThat(decoded.get().allBrokerIds()).containsExactly("b1");
    }

    @Test
    void legacyRegisterUserJson_isMappedToSlimRouteValue() {
        Optional<IMRouteValue> decoded = RouteValueCodec.decode(LEGACY_JSON);

        assertThat(decoded).as("旧线格式必须能回退解析，否则读点会把它当无记录").isPresent();
        IMRouteValue value = decoded.get();
        assertThat(value.getBrokerId()).isEqualTo("broker-2");
        assertThat(value.getDrivers()).containsOnlyKeys("MOBILE", "DESKTOP");
        assertThat(value.getDrivers().get("MOBILE"))
                .isEqualTo(new IMRouteValue.Driver("android", "broker-1", "1752000000000"));
        assertThat(value.getDrivers().get("DESKTOP").loginTime()).isNull();
        assertThat(value.allBrokerIds()).containsExactlyInAnyOrder("broker-1", "broker-2");
    }

    /** 用当前 mapper 写出的 IMRegisterUser 也走同一条回退路径（守住 mapper 配置漂移）。 */
    @Test
    void legacyWrittenByCurrentMapper_alsoDecodes() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("WEB", new IMRegisterUser.Driver("req", "web", "b9", "7"));
        String json = JacksonUtil.toJSONString(new IMRegisterUser().setUserId("u").setBrokerId("b9").setDrivers(drivers));
        assertThat(json).contains("com.xy.lucky.core.model.IMRegisterUser");

        Optional<IMRouteValue> decoded = RouteValueCodec.decode(json);

        assertThat(decoded).isPresent();
        assertThat(decoded.get().getDrivers().get("WEB")).isEqualTo(new IMRouteValue.Driver("web", "b9", "7"));
    }

    @Test
    void decodedDriversAreMutable_soCallersCanMerge() {
        IMRouteValue legacy = RouteValueCodec.decode(LEGACY_JSON).orElseThrow();
        legacy.getDrivers().put("WEB", new IMRouteValue.Driver("web", "b1", "1"));
        assertThat(legacy.getDrivers()).hasSize(3);

        // slim 记录 drivers 为 null 时也补成可变空 Map
        String noDrivers = JacksonUtil.toJSONString(new IMRouteValue().setBrokerId("b1"));
        IMRouteValue slim = RouteValueCodec.decode(noDrivers).orElseThrow();
        slim.getDrivers().put("WEB", new IMRouteValue.Driver("web", "b1", "1"));
        assertThat(slim.getDrivers()).hasSize(1);
    }

    @Test
    void garbageOrBlank_returnsEmpty() {
        assertThat(RouteValueCodec.decode("not json at all")).isEmpty();
        assertThat(RouteValueCodec.decode("{\"brokerId\":\"b1\"}")).as("无类型包装的裸 JSON 不是任一线格式").isEmpty();
        assertThat(RouteValueCodec.decode("[\"java.lang.String\",\"x\"]")).isEmpty();
        assertThat(RouteValueCodec.decode("")).isEmpty();
        assertThat(RouteValueCodec.decode("   ")).isEmpty();
        assertThat(RouteValueCodec.decode(null)).isEmpty();
    }
}
