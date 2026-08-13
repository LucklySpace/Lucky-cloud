package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMessageWrap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeviceChangeNotifierTest {

    private static final String KEY = IMConstant.USER_CACHE_PREFIX + "u1";

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private MessageBrokerPublisher messageBrokerPublisher;

    private DeviceChangeNotifier notifier;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        // 默认 rabbitmq 传输：resolveDownlinkDestination 直接返回 brokerId
        when(messageBrokerPublisher.transport()).thenReturn("rabbitmq");
        notifier = new DeviceChangeNotifier(stringRedisTemplate, messageBrokerPublisher);
        ReflectionTestUtils.setField(notifier, "deviceChangeNotifyEnabled", true);
    }

    private void givenRegistry(Map<String, IMRegisterUser.Driver> drivers, String userLevelBroker) {
        IMRegisterUser user = new IMRegisterUser().setUserId("u1").setDrivers(drivers);
        if (userLevelBroker != null) {
            user.setBrokerId(userLevelBroker);
        }
        when(valueOps.get(KEY)).thenReturn(JacksonUtil.toJSONString(user));
    }

    /**
     * 多端分连不同节点时必须投到**每个** broker：用户级 brokerId 是单值、会被后登录端覆盖，
     * 只发它的话先登录的那端永远收不到设备变更（与 allBrokerIds 的存在理由同源）。
     */
    @Test
    void shouldPublishToEveryBrokerOfMultiDeviceUser() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("d-m", "android", "broker-1", "1"));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-2", "2"));
        givenRegistry(drivers, "broker-2");

        notifier.notifyDeviceChanged("u1", "login");

        ArgumentCaptor<String> destination = ArgumentCaptor.forClass(String.class);
        verify(messageBrokerPublisher, times(2))
                .publish(destination.capture(), eq("u1"), anyString());
        assertThat(destination.getAllValues()).containsExactlyInAnyOrder("broker-1", "broker-2");
    }

    /**
     * 载荷契约：必须是 903 + ids=[本人] + data.eventType=device.online.changed。
     * 客户端按 `device.` 前缀路由；code/ids/eventType 任一漂了，端上就是静默不刷新。
     */
    @Test
    void shouldPublishBusinessNotificationCarryingDeviceEventType() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-1", "1"));
        givenRegistry(drivers, null);

        notifier.notifyDeviceChanged("u1", "login");

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messageBrokerPublisher).publish(eq("broker-1"), eq("u1"), payload.capture());

        // 用消费端同款解析（MessageHandler 就是 parsePlainObject）：
        // 发送端若误用类型化 mapper，这里会直接读不出来——正是要钉住的契约
        IMessageWrap<?> wrap = JacksonUtil.parsePlainObject(payload.getValue(), IMessageWrap.class);
        assertThat(wrap).as("载荷必须能被消费端 parsePlainObject 读出").isNotNull();
        assertThat(wrap.getCode()).isEqualTo(IMessageType.BUSINESS_NOTIFICATION.getCode());
        assertThat(wrap.getIds()).isEqualTo(java.util.List.of("u1"));

        Map<?, ?> event = (Map<?, ?>) wrap.getData();
        assertThat(event.get("eventType")).isEqualTo("device.online.changed");
        assertThat(event.get("recipientId")).isEqualTo("u1");
        assertThat(((Map<?, ?>) event.get("attributes")).get("reason")).isEqualTo("login");
    }

    /** 最后一端断开后注册表已删：无人可通知，不该发也不该炸。 */
    @Test
    void shouldSkipWhenNoDeviceLeft() {
        when(valueOps.get(KEY)).thenReturn(null);

        notifier.notifyDeviceChanged("u1", "logout");

        verify(messageBrokerPublisher, never()).publish(anyString(), anyString(), anyString());
    }

    /**
     * 通知是锦上添花：MQ 挂了也绝不能把异常抛回登录/断线清理主流程——
     * 否则一条通知发不出去就能让用户登不上。
     */
    @Test
    void shouldSwallowPublishFailureSoLoginNeverBreaks() {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("DESKTOP", new IMRegisterUser.Driver("d-d", "mac", "broker-1", "1"));
        givenRegistry(drivers, null);
        org.mockito.Mockito.doThrow(new RuntimeException("mq down"))
                .when(messageBrokerPublisher).publish(anyString(), anyString(), anyString());

        notifier.notifyDeviceChanged("u1", "login");  // 不抛即通过
    }

    @Test
    void shouldIgnoreBlankUserId() {
        notifier.notifyDeviceChanged("  ", "login");
        verify(messageBrokerPublisher, never()).publish(anyString(), anyString(), anyString());
    }
}
