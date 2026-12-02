package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.notify.channel.sms.SmsOutbox.Task;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.concurrent.Semaphore;

/**
 * 短信投递 Worker：消费 {@link SmsOutbox}，经 {@link SmsRouter} 服务商链发出。
 *
 * <p><b>重试边界</b>（对齐生产共识,拒绝无界重试）：
 * <ul>
 *   <li>整轮服务商链失败且为暂时性 → 指数退避后重投,至多 {@code maxAttempts} 轮；</li>
 *   <li>确定性失败（参数/模板/凭证类,{@code isPermanent()}）→ 不再重试,直接死信；</li>
 *   <li>任务超过投递时效（如验证码 TTL）→ 发送已无意义,弃投进死信；</li>
 *   <li>载荷解不开（密钥轮换/篡改）→ 确定性失败,死信,不无限重投。</li>
 * </ul>
 *
 * <p>并发以信号量约束（保护服务商配额）,每任务一个虚拟线程,退避 sleep 零成本。
 * 崩溃恢复:未 ACK 任务由任一实例经 pending 认领重投（{@code claimStale}）。渠道未启用时不启动。
 */
@Slf4j
@Component
public class SmsDeliveryWorker implements SmartLifecycle {

    /** 单次拉取批量与阻塞时长:小批量 + 短阻塞,停机响应快且不空转。 */
    private static final int READ_BATCH = 16;
    private static final Duration READ_BLOCK = Duration.ofSeconds(2);
    /** pending 认领:空闲超过该时长视为持有者已挂。 */
    private static final Duration CLAIM_MIN_IDLE = Duration.ofSeconds(90);
    private static final Duration CLAIM_INTERVAL = Duration.ofSeconds(30);

    private final SmsOutbox outbox;
    private final SmsRouter router;
    private final SmsChannelProperties properties;
    private final SmsSendLogRecorder logRecorder;
    private final MeterRegistry meterRegistry;
    private final String consumerName;

    private volatile boolean running;
    private Thread dispatcher;
    private Semaphore concurrency;

    public SmsDeliveryWorker(SmsOutbox outbox,
                             SmsRouter router,
                             SmsChannelProperties properties,
                             SmsSendLogRecorder logRecorder,
                             ObjectProvider<MeterRegistry> meterRegistry) {
        this.outbox = outbox;
        this.router = router;
        this.properties = properties;
        this.logRecorder = logRecorder;
        this.meterRegistry = meterRegistry.getIfAvailable();
        this.consumerName = ManagementFactory.getRuntimeMXBean().getName();
    }

    @Override
    public void start() {
        if (!properties.isEnabled()) {
            log.info("event=notify.sms.worker action=start status=skipped reason=channel-disabled");
            return;
        }
        concurrency = new Semaphore(Math.max(1, properties.getOutbox().getConcurrency()));
        running = true;
        dispatcher = Thread.ofVirtual().name("notify-sms-dispatcher").start(this::dispatchLoop);
        log.info("event=notify.sms.worker action=start consumer={} concurrency={}",
                consumerName, properties.getOutbox().getConcurrency());
    }

    @Override
    public void stop() {
        running = false;
        if (dispatcher != null) {
            dispatcher.interrupt();
            try {
                dispatcher.join(Duration.ofSeconds(5));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // 在途任务随 JVM 退出中断;未 ACK 的会作为 pending 被下一个实例认领重投,不丢任务
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void dispatchLoop() {
        long lastClaimAt = 0L;
        while (running) {
            try {
                for (MapRecord<String, Object, Object> record : outbox.read(consumerName, READ_BATCH, READ_BLOCK)) {
                    submit(record);
                }
                long now = System.currentTimeMillis();
                if (now - lastClaimAt >= CLAIM_INTERVAL.toMillis()) {
                    lastClaimAt = now;
                    for (MapRecord<String, Object, Object> record
                            : outbox.claimStale(consumerName, CLAIM_MIN_IDLE, READ_BATCH)) {
                        submit(record);
                    }
                }
            } catch (Exception e) {
                if (running) {
                    log.error("event=notify.sms.worker action=loop status=error err={}", e.getMessage(), e);
                    sleepQuietly(Duration.ofSeconds(2));
                }
            }
        }
    }

    private void submit(MapRecord<String, Object, Object> record) {
        try {
            concurrency.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        Thread.ofVirtual().name("notify-sms-task").start(() -> {
            try {
                process(record);
            } catch (Exception e) {
                // 兜底:process 内已覆盖预期失败路径,此处只挡意外,任务留在 pending 等认领重投
                log.error("event=notify.sms.worker action=task status=error recordId={} err={}",
                        record.getId(), e.getMessage(), e);
            } finally {
                concurrency.release();
            }
        });
    }

    /** 单任务处理（包级可见供单测直接驱动重试/死信/过期语义）。 */
    void process(MapRecord<String, Object, Object> record) {
        Task task;
        try {
            task = outbox.decode(record);
        } catch (IllegalStateException e) {
            // 解不开的任务重投也解不开:直接死信,taskId 尽量保留供排障
            String taskId = String.valueOf(record.getValue().getOrDefault("tid", record.getId().getValue()));
            log.error("event=notify.sms.deliver status=undecodable taskId={} reason={}", taskId, e.getMessage());
            logRecorder.terminal(taskId, SmsSendStatus.DEAD, 0, "undecodable", e.getMessage());
            finish(record, taskId, "***", "dead", e.getMessage());
            return;
        }

        String taskId = task.taskId();
        String phone = task.payload().phone();
        String masked = SmsSendLogRecorder.maskPhone(phone);
        long now = System.currentTimeMillis();
        if (task.expiresAtMillis() > 0 && now > task.expiresAtMillis()) {
            log.warn("event=notify.sms.deliver status=expired taskId={} phone={} ageMs={}",
                    taskId, masked, now - task.enqueuedAtMillis());
            logRecorder.terminal(taskId, SmsSendStatus.EXPIRED, 0, "expired", "任务积压超过投递时效");
            finish(record, taskId, masked, "expired", "任务积压超过投递时效");
            return;
        }

        int maxAttempts = Math.max(1, properties.getOutbox().getMaxAttempts());
        Duration backoff = properties.getOutbox().getRetryBackoff();
        SmsProviderException last = null;

        int attempt = 1;
        for (; attempt <= maxAttempts; attempt++) {
            try {
                String provider = router.send(phone, task.payload().templateCode(),
                        task.payload().text(), task.payload().variables());
                log.info("event=notify.sms.deliver status=success taskId={} phone={} provider={} attempt={}",
                        taskId, masked, provider, attempt);
                count("delivered");
                logRecorder.sent(taskId, provider, attempt);
                outbox.ack(record.getId());
                return;
            } catch (SmsProviderException e) {
                last = e;
                log.warn("event=notify.sms.deliver status=retrying taskId={} phone={} attempt={} permanent={} reason={}",
                        taskId, masked, attempt, e.isPermanent(), e.getMessage());
                if (e.isPermanent() || attempt >= maxAttempts) {
                    break;
                }
                if (!running) {
                    // 停机中:不再退避重试,也不判死——任务留在 pending,由其它实例认领重投
                    log.info("event=notify.sms.deliver status=deferred taskId={} reason=shutdown", taskId);
                    return;
                }
                sleepQuietly(backoffFor(backoff, attempt));
            }
        }

        String reason = last != null ? last.getMessage() : "unknown";
        int usedAttempts = Math.min(attempt, maxAttempts);
        log.error("event=notify.sms.deliver status=dead taskId={} phone={} reason={}", taskId, masked, reason);
        logRecorder.terminal(taskId, SmsSendStatus.DEAD, usedAttempts,
                last != null && last.isPermanent() ? "permanent" : "transient", reason);
        finish(record, taskId, masked, "dead", reason);
    }

    private void finish(MapRecord<String, Object, Object> record,
                        String taskId, String maskedPhone, String outcome, String reason) {
        count(outcome);
        outbox.deadLetter(taskId, maskedPhone, reason);
        outbox.ack(record.getId());
    }

    /** 指数退避:base × 2^(attempt-1)。纯函数供单测。 */
    static Duration backoffFor(Duration base, int attempt) {
        long millis = Math.max(0, base.toMillis());
        return Duration.ofMillis(millis << Math.min(attempt - 1, 10));
    }

    private void count(String outcome) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder("notify.sms.send")
                .description("SMS delivery outcomes")
                .tag("outcome", outcome)
                .register(meterRegistry)
                .increment();
    }

    private static void sleepQuietly(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
