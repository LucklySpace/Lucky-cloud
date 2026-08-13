package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMRegisterUser;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在线注册表（Redis {@code im:user:*}）的**线格式**回归。
 *
 * <p>这张表由 im-connect 用 {@code JacksonUtil.MAPPER}（{@code DefaultTyping.EVERYTHING}）写入，
 * 却被<b>两套不同的 Jackson</b>读取：
 * <ul>
 *   <li>im-connect 自己（ChannelCleanupHelper / DeviceChangeNotifier）——EVERYTHING 型 mapper；</li>
 *   <li>im-message（getOnlineUser）——Spring {@code GenericJacksonJsonRedisSerializer}（Jackson 3），按字段具体类型读。</li>
 * </ul>
 *
 * <p>EVERYTHING 会把非 "natural type"（String/Boolean/Integer/Double 之外）包成
 * {@code ["java.lang.Long",123]}。于是 {@code Long} 字段陷入死局：写方包装 → im-message 读不了；
 * 强行不包装 → EVERYTHING 自己又读不回。两个读取方要求相互矛盾。
 * 真实事故：给 Driver 加 {@code Long loginTime} 后 queryOnlineDevices 与消息路由同时炸。
 * 解法是 loginTime 用 <b>String</b> 承载（natural type，两套 mapper 都读成裸值）。
 *
 * <p>本测试守住「写成裸字符串、且 EVERYTHING 能读回」——给注册表加字段务必沿用 String，
 * 不要引入裸的 Long/枚举/嵌套对象。
 */
class RegistryWireFormatTest {

    private static String serialize(IMRegisterUser.Driver driver) {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("DESKTOP", driver);
        return JacksonUtil.toJSONString(new IMRegisterUser().setUserId("u1").setDrivers(drivers));
    }

    /**
     * 核心回归：loginTime 必须是裸字符串。一旦出现 {@code java.lang.Long} 包装，
     * im-message 侧读整张注册表就会 MismatchedInputException，消息路由随之全挂。
     */
    @Test
    void loginTimeIsWrittenAsPlainStringNeverTypeWrapped() {
        String json = serialize(new IMRegisterUser.Driver("d", "mac", "b1", "1752000000000"));

        assertThat(json).contains("\"loginTime\":\"1752000000000\"");
        assertThat(json)
                .as("出现类型包装 → im-message 侧整表解析失败")
                .doesNotContain("java.lang.Long")
                .doesNotContain("java.lang.Integer");
    }

    /** 灰度期老记录没有 loginTime：写成 null，不能变成类型包装的怪东西。 */
    @Test
    void nullLoginTimeStaysNull() {
        String json = serialize(new IMRegisterUser.Driver("d", "mac", "b1", null));

        assertThat(json).contains("\"loginTime\":null");
        assertThat(json).doesNotContain("java.lang.Long");
    }

    /** im-connect 自己（EVERYTHING mapper）能原样读回，且路由依据 allBrokerIds 不受影响。 */
    @Test
    void everythingMapperRoundTrips() {
        String json = serialize(new IMRegisterUser.Driver("d", "mac", "b1", "1752000000000"));

        IMRegisterUser parsed = JacksonUtil.parseObject(json, IMRegisterUser.class);

        assertThat(parsed).as("im-connect 自身必须读得回来").isNotNull();
        assertThat(parsed.getDrivers().get("DESKTOP").loginTime()).isEqualTo("1752000000000");
        assertThat(parsed.allBrokerIds()).containsExactly("b1");
    }
}
