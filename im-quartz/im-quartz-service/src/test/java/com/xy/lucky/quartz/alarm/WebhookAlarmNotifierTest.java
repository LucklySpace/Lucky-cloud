package com.xy.lucky.quartz.alarm;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * 告警通道的安全网:
 * <ul>
 *   <li>未配 webhook / 关闭时 {@code send} 返回 false 且不外呼(默认零副作用);</li>
 *   <li>便捷方法(失败/超时)在任何情况下都<b>不得抛异常</b>——告警是旁路,绝不能反噬任务执行。</li>
 * </ul>
 * 仅覆盖「不外呼」路径,不触发真实网络。
 */
class WebhookAlarmNotifierTest {

    private WebhookAlarmNotifier notifier(boolean enabled, String url) {
        AlarmProperties props = new AlarmProperties();
        props.setEnabled(enabled);
        props.setWebhookUrl(url);
        return new WebhookAlarmNotifier(props, new ObjectMapper(), new ResilientCallExecutor(
                CircuitBreakerRegistry.ofDefaults(), BulkheadRegistry.ofDefaults()));
    }

    private TaskInfoEntity sampleTask() {
        TaskInfoEntity task = new TaskInfoEntity();
        task.setId(1L);
        task.setJobName("demo");
        task.setJobGroup("DEFAULT");
        task.setTriggerType(TriggerType.REMOTE);
        task.setAppName("im-message");
        task.setAlarmEmail("ops@example.com");
        return task;
    }

    @Test
    void noopWhenWebhookUnconfigured() {
        WebhookAlarmNotifier notifier = notifier(true, "");
        Map<String, Object> payload = new HashMap<>();
        payload.put("type", "TASK_FAILURE");
        assertThat(notifier.send(payload)).isFalse();
        notifier.shutdown();
    }

    @Test
    void noopWhenDisabledEvenWithUrl() {
        WebhookAlarmNotifier notifier = notifier(false, "http://127.0.0.1:1/hook");
        assertThat(notifier.send(Map.of("type", "CUSTOM"))).isFalse();
        notifier.shutdown();
    }

    @Test
    void convenienceMethodsNeverThrow() {
        WebhookAlarmNotifier notifier = notifier(true, "");
        assertThatCode(() -> notifier.notifyTaskFailure(sampleTask(), 3, new RuntimeException("boom")))
                .doesNotThrowAnyException();
        assertThatCode(() -> notifier.notifyTaskTimeout(sampleTask(), 0, 30))
                .doesNotThrowAnyException();
        assertThatCode(() -> notifier.notifyTaskFailure(sampleTask(), 0, null))
                .doesNotThrowAnyException();
        notifier.shutdown();
    }
}
