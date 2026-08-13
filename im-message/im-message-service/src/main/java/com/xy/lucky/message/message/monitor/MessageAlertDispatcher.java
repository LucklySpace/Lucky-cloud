package com.xy.lucky.message.message.monitor;

import com.xy.lucky.utils.json.JacksonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 消息链路告警外呼：周期评估 {@link MessageAlertHealthIndicator} 的健康裁决，异常时把告警<b>主动推</b>到
 * 外部 webhook（钉钉/飞书/企业微信机器人或自建告警网关），补齐「只有 /actuator/health 被动可查、无人主动通知」的缺口。
 *
 * <p>仅当配置了 {@code lucky.im.message.alert.notify.webhook-url} 时启用（{@link ConditionalOnProperty}）。
 * 采用<b>边沿触发 + 冷却</b>：首次转异常立即报、持续异常按冷却期重报、恢复时补一条恢复通知，避免告警风暴。
 * 投递异步且尽力而为，任何失败只记日志，绝不反噬消息主流程。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lucky.im.message.alert.notify", name = "webhook-url")
public class MessageAlertDispatcher implements SmartLifecycle {

    enum Decision {
        /** 需要发送异常告警。 */ ALERT,
        /** 需要发送恢复通知。 */ RECOVER,
        /** 仍异常但在冷却期内，抑制。 */ SUPPRESS,
        /** 持续正常，无需通知。 */ OK
    }

    private final MessageAlertHealthIndicator healthIndicator;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    @Value("${lucky.im.message.alert.notify.webhook-url:}")
    private String webhookUrl;
    @Value("${lucky.im.message.alert.notify.check-interval-seconds:30}")
    private long checkIntervalSeconds;
    @Value("${lucky.im.message.alert.notify.re-alert-cooldown-seconds:300}")
    private long reAlertCooldownSeconds;
    @Value("${spring.application.name:im-message}")
    private String serviceName;

    private final AtomicBoolean running = new AtomicBoolean();
    private volatile ScheduledExecutorService scheduler;
    private volatile boolean lastDown = false;
    private volatile long lastAlertAt = 0L;

    public MessageAlertDispatcher(MessageAlertHealthIndicator healthIndicator) {
        this.healthIndicator = healthIndicator;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon(true).name("message-alert-dispatcher").factory());
        long interval = Math.max(5L, checkIntervalSeconds);
        scheduler.scheduleWithFixedDelay(this::evaluateSafely, interval, interval, TimeUnit.SECONDS);
        log.info("消息告警外呼已启用: 检查间隔={}s, 重报冷却={}s", interval, reAlertCooldownSeconds);
    }

    private void evaluateSafely() {
        try {
            evaluate();
        } catch (Exception e) {
            log.warn("消息告警评估异常: {}", e.getMessage());
        }
    }

    void evaluate() {
        Health health = healthIndicator.health();
        boolean down = Status.DOWN.equals(health.getStatus());
        long now = System.currentTimeMillis();
        Decision decision = decide(down, lastDown, now, lastAlertAt, Math.max(0L, reAlertCooldownSeconds) * 1000L);
        switch (decision) {
            case ALERT -> {
                sendWebhook("DOWN", health, now);
                lastAlertAt = now;
            }
            case RECOVER -> sendWebhook("RECOVERED", health, now);
            case SUPPRESS, OK -> {
                // 冷却期内的持续异常 / 持续正常：不外呼
            }
        }
        lastDown = down;
    }

    /** 纯决策：边沿触发 + 冷却，可单测。 */
    static Decision decide(boolean down, boolean prevDown, long now, long lastAlertAt, long cooldownMs) {
        if (down) {
            if (!prevDown) {
                return Decision.ALERT;
            }
            return now - lastAlertAt >= cooldownMs ? Decision.ALERT : Decision.SUPPRESS;
        }
        return prevDown ? Decision.RECOVER : Decision.OK;
    }

    private void sendWebhook(String state, Health health, long now) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("service", serviceName);
            payload.put("state", state);
            payload.put("timestamp", now);
            payload.put("details", health.getDetails());
            payload.put("text", "[" + serviceName + "] 消息链路健康告警: " + state);
            HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JacksonUtils.toJSONString(payload)))
                    .build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((response, ex) -> {
                        if (ex != null) {
                            log.warn("消息告警 webhook 投递失败: {}", ex.getMessage());
                        }
                    });
        } catch (Exception e) {
            log.warn("消息告警 webhook 构造/发送失败: {}", e.getMessage());
        }
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        ScheduledExecutorService current = scheduler;
        if (current != null) {
            current.shutdownNow();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }
}
