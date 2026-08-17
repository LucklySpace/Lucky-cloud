package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.redis.RedisSerializationFactory;
import com.xy.lucky.utils.json.JacksonUtils;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在线路由值 {@link IMRouteValue}（Redis {@code im:route:*} / 旧 {@code im:user:*} 的 value）**线格式**回归。
 *
 * <p>这张表由 im-connect 用 {@link JacksonUtil}（{@code NON_FINAL_AND_RECORDS} + {@code WRAPPER_ARRAY}）写入，
 * 却被<b>两套不同的 Jackson</b>读取：im-connect 自己（同 mapper），以及 im-message/im-live（共享
 * {@link JacksonUtils} 的三 mapper 回退链，命中 {@code legacyWrapperTypedMapper}）。
 *
 * <p>{@code WRAPPER_ARRAY} 会把非 "natural type"（String/Boolean/Integer/Double 之外）包成
 * {@code ["java.lang.Long",123]}，另一侧读不了 → 整表解析失败、消息路由全挂。故 {@code loginTime} 用
 * <b>String</b> 承载。本测试<b>同时验证写方与跨读方</b>（这正是本模块新增 test 域依赖 im-starter-common 的原因）：
 * 用 im-connect 写、用 im-message 侧的 {@link JacksonUtils} 读，闭环钉死契约。
 */
class RouteValueWireFormatTest {

    private static IMRouteValue routeValue(Map<String, IMRouteValue.Driver> drivers, String userLevelBroker) {
        return new IMRouteValue().setBrokerId(userLevelBroker).setDrivers(drivers);
    }

    private static Map<String, IMRouteValue.Driver> oneDesktop(String loginTime) {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        drivers.put("DESKTOP", new IMRouteValue.Driver("mac", "b1", loginTime));
        return drivers;
    }

    /** 核心回归：loginTime 必须是裸字符串，绝不出现 Long/Integer 类型包装。 */
    @Test
    void loginTimeIsWrittenAsPlainStringNeverTypeWrapped() {
        String json = JacksonUtil.toJSONString(routeValue(oneDesktop("1752000000000"), "b1"));

        assertThat(json).contains("\"loginTime\":\"1752000000000\"");
        assertThat(json)
                .as("出现类型包装 → im-message 侧整表解析失败")
                .doesNotContain("java.lang.Long")
                .doesNotContain("java.lang.Integer");
        // 类名必须落在 com.xy.lucky 包下（多态校验器放行），否则跨读方拒绝反序列化
        assertThat(json).contains("com.xy.lucky.core.model.IMRouteValue");
    }

    /** 灰度期老记录无 loginTime：写成 null，不能变成类型包装的怪东西。 */
    @Test
    void nullLoginTimeStaysNull() {
        String json = JacksonUtil.toJSONString(routeValue(oneDesktop(null), "b1"));

        assertThat(json).contains("\"loginTime\":null");
        assertThat(json).doesNotContain("java.lang.Long");
    }

    /** im-connect 自己（同 mapper）能原样读回，路由依据 allBrokerIds 不受影响。 */
    @Test
    void connectMapperRoundTrips() {
        String json = JacksonUtil.toJSONString(routeValue(oneDesktop("1752000000000"), "b1"));

        IMRouteValue parsed = JacksonUtil.parseObject(json, IMRouteValue.class);

        assertThat(parsed).as("im-connect 自身必须读得回来").isNotNull();
        assertThat(parsed.getDrivers().get("DESKTOP").loginTime()).isEqualTo("1752000000000");
        assertThat(parsed.getDrivers().get("DESKTOP").deviceType()).isEqualTo("mac");
        assertThat(parsed.allBrokerIds()).containsExactly("b1");
    }

    /**
     * <b>跨读方契约（迁移最关键守卫）</b>：忠实复刻 im-message/im-live 的真实读路径——
     * connect 用 {@link JacksonUtil} 写出的类型化 JSON 以裸串存 Redis，读方 {@code RedisTemplate} 的
     * {@code GenericJacksonJsonRedisSerializer}（{@link RedisSerializationFactory}）先把裸串还原成中间对象，
     * 再交共享 {@link JacksonUtils} 还原为 {@link IMRouteValue}。多端 driver 与 allBrokerIds 必须完全一致。
     */
    @Test
    void crossReadByMessageReadPath() {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        drivers.put("DESKTOP", new IMRouteValue.Driver("mac", "broker-1", "1752000000000"));
        drivers.put("MOBILE", new IMRouteValue.Driver("android", "broker-2", "1752000000001"));
        String json = JacksonUtil.toJSONString(routeValue(drivers, "broker-2"));

        IMRouteValue read = readAsMessageSideDoes(json);

        assertThat(read).as("im-message 侧必须能跨读 im-connect 写出的路由值").isNotNull();
        assertThat(read.getDrivers()).containsOnlyKeys("DESKTOP", "MOBILE");
        assertThat(read.getDrivers().get("DESKTOP").deviceType()).isEqualTo("mac");
        assertThat(read.getDrivers().get("DESKTOP").loginTime()).isEqualTo("1752000000000");
        assertThat(read.allBrokerIds()).containsExactlyInAnyOrder("broker-1", "broker-2");
    }

    /** 空 driver + 仅用户级 brokerId（旧数据/单端兜底）：跨读后 allBrokerIds 回退到用户级 broker。 */
    @Test
    void fallsBackToUserLevelBrokerWhenDriversHaveNone() {
        String json = JacksonUtil.toJSONString(routeValue(new HashMap<>(), "b-fallback"));

        IMRouteValue read = readAsMessageSideDoes(json);

        assertThat(read).isNotNull();
        assertThat(read.allBrokerIds()).containsExactly("b-fallback");
    }

    /**
     * 复刻 im-message/im-live 读路径：Redis 里存的是 connect 写出的裸 JSON 串（StringRedisTemplate），
     * 读方 RedisTemplate 用 {@code GenericJacksonJsonRedisSerializer} 反序列化成中间对象（对类型化 WRAPPER_ARRAY
     * 会得到 List），再由共享 JacksonUtils 的回退链还原成目标类型——与 {@code RouteRegistryReader#toRouteValue} 同路。
     */
    private static IMRouteValue readAsMessageSideDoes(String connectWrittenJson) {
        Object viaRedisSerializer = RedisSerializationFactory.valueSerializer()
                .deserialize(connectWrittenJson.getBytes(StandardCharsets.UTF_8));
        return JacksonUtils.parseObject(viaRedisSerializer, IMRouteValue.class);
    }
}
