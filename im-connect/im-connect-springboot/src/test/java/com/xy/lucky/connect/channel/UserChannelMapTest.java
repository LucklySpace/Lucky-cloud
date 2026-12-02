package com.xy.lucky.connect.channel;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.core.enums.IMDeviceType;
import io.netty.channel.Channel;
import io.netty.channel.DefaultChannelId;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UserChannelMap} 单元测试。
 * <p>
 * 用 Netty {@link EmbeddedChannel} 作为确定性连接，聚焦 compute 原子化重构后的关键不变量：
 * 同组互斥踢人、单点登录踢其他组、按 channelId 幂等清理（陈旧 close 不误删新连接）、
 * 末位连接清空后用户键回收、多端并存。全程无并发，行为可复现。
 */
class UserChannelMapTest {

    private UserChannelMap userChannelMap;
    private NettyProperties nettyProperties;

    @BeforeEach
    void setUp() {
        userChannelMap = new UserChannelMap();
        nettyProperties = new NettyProperties();
        ReflectionTestUtils.setField(userChannelMap, "nettyProperties", nettyProperties);
    }

    private void multiDevice(boolean enabled) {
        ReflectionTestUtils.setField(nettyProperties, "multiDeviceEnabled", enabled);
    }

    private Channel newChannel() {
        // 每个 EmbeddedChannel 必须使用唯一 ChannelId：默认 EmbeddedChannelId 是常量，
        // 会使所有连接的 asLongText() 相同，从而错误命中/绕过按 channelId 的匹配逻辑。
        return new EmbeddedChannel(DefaultChannelId.newInstance());
    }

    @Test
    void addChannel_thenGetChannel_returnsSameChannel() {
        multiDevice(true);
        Channel c1 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.WEB);

        assertThat(userChannelMap.getChannel("u1", IMDeviceType.WEB)).isSameAs(c1);
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
    }

    @Test
    void sameGroup_secondChannel_replacesAndKicksOld() {
        multiDevice(true);
        Channel c1 = newChannel();
        Channel c2 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.ANDROID); // MOBILE 组
        userChannelMap.addChannel("u1", c2, IMDeviceType.IOS);     // 同为 MOBILE 组 → 顶替 c1

        assertThat(c1.isActive()).as("旧同组连接应被踢下线").isFalse();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.ANDROID)).isSameAs(c2);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);
    }

    @Test
    void staleCloseFuture_doesNotEvictNewChannel() {
        multiDevice(true);
        Channel c1 = newChannel();
        Channel c2 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.ANDROID);
        userChannelMap.addChannel("u1", c2, IMDeviceType.IOS); // 顶替并关闭 c1，c1 的 closeFuture 触发 removeByChannel(c1)

        // 再次显式触发陈旧连接清理，必须幂等：不能误删已在位的 c2
        userChannelMap.removeByChannel(c1);

        assertThat(userChannelMap.getChannel("u1", IMDeviceType.IOS)).isSameAs(c2);
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);
    }

    @Test
    void singleDevice_kicksOtherGroups() {
        multiDevice(false);
        Channel web = newChannel();
        Channel mobile = newChannel();

        userChannelMap.addChannel("u1", web, IMDeviceType.WEB);
        userChannelMap.addChannel("u1", mobile, IMDeviceType.ANDROID); // 单设备：应踢掉 WEB

        assertThat(web.isActive()).as("单点登录应踢掉其他组连接").isFalse();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.WEB)).isNull();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.ANDROID)).isSameAs(mobile);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
    }

    @Test
    void removeByChannel_lastChannel_removesUserKey() {
        multiDevice(true);
        Channel c1 = newChannel();
        userChannelMap.addChannel("u1", c1, IMDeviceType.WEB);
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);

        c1.close(); // closeFuture 触发 removeByChannel → 末位连接，回收用户键

        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(0);
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.WEB)).isNull();
    }

    @Test
    void multiDevice_differentGroups_coexist() {
        multiDevice(true);
        Channel web = newChannel();
        Channel mobile = newChannel();
        Channel desktop = newChannel();

        userChannelMap.addChannel("u1", web, IMDeviceType.WEB);
        userChannelMap.addChannel("u1", mobile, IMDeviceType.ANDROID);
        userChannelMap.addChannel("u1", desktop, IMDeviceType.MAC);

        assertThat(web.isActive()).isTrue();
        assertThat(mobile.isActive()).isTrue();
        assertThat(desktop.isActive()).isTrue();
        assertThat(userChannelMap.getChannelsByUser("u1")).hasSize(3);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(3);
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);
    }

    /**
     * 回归：同一 channel 重复登录换了设备分组（如握手 deviceType=web，登录帧改报 android）。
     * 旧组槽必须被清空，否则它成了死引用：该组永远"在线"，后来真正的 WEB 连接被误踢，且 close 只按新标签清理。
     */
    @Test
    void sameChannel_rebindsToAnotherGroup_leavesNoDanglingRefInOldSlot() {
        multiDevice(true);
        Channel c1 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.WEB);
        userChannelMap.addChannel("u1", c1, IMDeviceType.ANDROID); // 同一 channel 换到 MOBILE 组

        assertThat(userChannelMap.getChannel("u1", IMDeviceType.WEB)).as("旧组槽不得残留死引用").isNull();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.ANDROID)).isSameAs(c1);
        assertThat(c1.isActive()).as("换组是同一连接，不能把自己踢掉").isTrue();
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
        assertThat(userChannelMap.getChannelsByUser("u1")).containsExactly(c1);

        // 真正的新 WEB 连接进来不该被「幽灵旧槽」影响，且关闭 c1 后用户键整体回收
        Channel web = newChannel();
        userChannelMap.addChannel("u1", web, IMDeviceType.WEB);
        assertThat(web.isActive()).isTrue();
        c1.close();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.ANDROID)).isNull();
        assertThat(userChannelMap.getChannelsByUser("u1")).containsExactly(web);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
    }

    /** 同一 channel 换了用户（罕见：复用连接重新登录另一账号）：旧用户槽也必须移出。 */
    @Test
    void sameChannel_rebindsToAnotherUser_leavesNoDanglingRef() {
        multiDevice(true);
        Channel c1 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.WEB);
        userChannelMap.addChannel("u2", c1, IMDeviceType.WEB);

        assertThat(userChannelMap.getChannel("u1", IMDeviceType.WEB)).isNull();
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(1);
        assertThat(userChannelMap.getChannel("u2", IMDeviceType.WEB)).isSameAs(c1);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
    }

    /** 同组重登（同一 channel、同分组）：原地覆盖，计数不变、不踢自己。 */
    @Test
    void sameChannel_sameGroup_isIdempotent() {
        multiDevice(true);
        Channel c1 = newChannel();

        userChannelMap.addChannel("u1", c1, IMDeviceType.ANDROID);
        userChannelMap.addChannel("u1", c1, IMDeviceType.IOS); // 同为 MOBILE 组

        assertThat(c1.isActive()).isTrue();
        assertThat(userChannelMap.getChannel("u1", IMDeviceType.IOS)).isSameAs(c1);
        assertThat(userChannelMap.getTotalConnectionCount()).isEqualTo(1);
    }

    @Test
    void removeChannel_withClose_closesAndEvicts() {
        multiDevice(true);
        Channel c1 = newChannel();
        userChannelMap.addChannel("u1", c1, IMDeviceType.WEB);

        userChannelMap.removeChannel("u1", IMDeviceType.WEB.getType(), true);

        assertThat(c1.isActive()).isFalse();
        assertThat(userChannelMap.getOnlineUserCount()).isEqualTo(0);
    }
}
