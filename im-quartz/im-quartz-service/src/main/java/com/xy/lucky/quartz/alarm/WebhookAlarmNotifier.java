package com.xy.lucky.quartz.alarm;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.resilience.ResilientCallExecutor;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 默认告警通道:Webhook(POST JSON)。
 *
 * <p>设计取舍:
 * <ul>
 *   <li><b>默认不外呼</b>——未配 {@code webhookUrl} 即 no-op,避免空环境下每次失败都打无用日志/连接;</li>
 *   <li><b>异步 + 单线程串行</b>——告警投递在独立守护线程上跑,绝不占用 Quartz 工作线程;串行保证同一批
 *       告警按序,量小无需并发;</li>
 *   <li><b>只吞不抛</b>——任何序列化/网络异常都在此消化,调用方(DispatchJob)不受影响。</li>
 * </ul>
 * 用 JDK 原生 HttpClient(无需引三方 HTTP 依赖,与 im-auth 短信通道自实现同思路)。
 */
@Slf4j
@Component
public class WebhookAlarmNotifier implements AlarmNotifier {

    private static final String NODE = ManagementFactory.getRuntimeMXBean().getName();
    private static final int MAX_ERROR_LEN = 2000;

    private final AlarmProperties properties;
    private final ObjectMapper objectMapper;
    private final ResilientCallExecutor resilientCallExecutor;
    private final HttpClient httpClient;
    private final ExecutorService dispatchPool;
    /** 邮件通道(通知中心);测试/纯 webhook 场景可为 null。 */
    private final NotificationCenterAlarmNotifier emailNotifier;

    public WebhookAlarmNotifier(AlarmProperties properties,
                                ObjectMapper objectMapper,
                                ResilientCallExecutor resilientCallExecutor) {
        this(properties, objectMapper, resilientCallExecutor, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public WebhookAlarmNotifier(AlarmProperties properties,
                                ObjectMapper objectMapper,
                                ResilientCallExecutor resilientCallExecutor,
                                @org.springframework.beans.factory.annotation.Autowired(required = false)
                                NotificationCenterAlarmNotifier emailNotifier) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.resilientCallExecutor = resilientCallExecutor;
        this.emailNotifier = emailNotifier;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(200, properties.getTimeoutMs())))
                .build();
        this.dispatchPool = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "quartz-alarm-notifier");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public void notifyTaskFailure(TaskInfoEntity task, int retryRound, Throwable cause) {
        Map<String, Object> payload = basePayload("TASK_FAILURE", task);
        payload.put("retryRound", retryRound);
        payload.put("error", truncate(cause == null ? null : cause.toString()));
        send(payload);
        emailQuietly("失败", task, Map.of("retryRound", retryRound, "error", truncate(cause == null ? "-" : cause.toString())));
    }

    @Override
    public void notifyTaskTimeout(TaskInfoEntity task, int retryRound, long timeoutSeconds) {
        Map<String, Object> payload = basePayload("TASK_TIMEOUT", task);
        payload.put("retryRound", retryRound);
        payload.put("timeoutSeconds", timeoutSeconds);
        send(payload);
        emailQuietly("超时", task, Map.of("retryRound", retryRound, "error", "执行超时 " + timeoutSeconds + "s"));
    }

    /** 邮件通道(通知中心)旁路投递:异步、只吞不抛。 */
    private void emailQuietly(String type, TaskInfoEntity task, Map<String, Object> details) {
        if (emailNotifier == null) {
            return;
        }
        try {
            dispatchPool.submit(() -> emailNotifier.sendEmail(type, task, details));
        } catch (Exception e) {
            log.warn("提交告警邮件失败(不影响任务)", e);
        }
    }

    @Override
    public boolean send(Map<String, Object> payload) {
        if (!properties.isEnabled() || !StringUtils.hasText(properties.getWebhookUrl())) {
            log.debug("告警通道未启用/未配置 webhook,跳过: type={}", payload == null ? null : payload.get("type"));
            return false;
        }
        final String json;
        try {
            Map<String, Object> body = payload == null ? new LinkedHashMap<>() : payload;
            body.putIfAbsent("node", NODE);
            body.putIfAbsent("timestamp", Instant.now().toString());
            json = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            log.warn("告警载荷序列化失败,放弃投递", e);
            return false;
        }
        // 异步投递:告警是旁路,绝不占用调度线程
        dispatchPool.submit(() -> post(json));
        return true;
    }

    private void post(String json) {
        try {
            resilientCallExecutor.execute("quartz-alarm-webhook", () -> {
                postOnce(json);
                return null;
            });
        } catch (Exception e) {
            log.warn("告警 webhook 投递失败: reason={}", e.getClass().getSimpleName());
        }
    }

    private void postOnce(String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.getWebhookUrl()))
                .timeout(Duration.ofMillis(Math.max(200, properties.getTimeoutMs())))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("webhook returned HTTP " + response.statusCode());
        }
    }

    private Map<String, Object> basePayload(String type, TaskInfoEntity task) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", type);
        if (task != null) {
            payload.put("taskId", task.getId());
            payload.put("jobName", task.getJobName());
            payload.put("jobGroup", task.getJobGroup());
            payload.put("triggerType", task.getTriggerType() == null ? null : task.getTriggerType().name());
            payload.put("appName", task.getAppName());
            payload.put("jobHandler", task.getJobHandler());
            payload.put("alarmEmail", task.getAlarmEmail());
        }
        return payload;
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_ERROR_LEN ? value : value.substring(0, MAX_ERROR_LEN);
    }

    @PreDestroy
    void shutdown() {
        dispatchPool.shutdown();
    }
}
