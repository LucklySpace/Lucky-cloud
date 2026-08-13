package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.auth.service.SmsService;
import com.xy.lucky.auth.sms.SmsChannel.SmsChannelException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Semaphore;

/**
 * 短信投递 Worker：消费 {@link SmsSendOutbox}，生成验证码并经渠道链发出。
 *
 * <p>验证码在<b>投递侧</b>生成（而非受理侧）：受理只入队手机号上下文，明文码从不落任何存储，
 * 且「先存 HMAC 后发送」的顺序保证用户收到短信时码一定可校验。
 *
 * <p><b>重试边界</b>（对齐生产共识,拒绝无界重试）：
 * <ul>
 *   <li>整轮渠道链失败且为暂时性 → 指数退避后重投,至多 {@code maxAttempts} 轮；</li>
 *   <li>确定性失败（参数/模板/凭证类,{@code isPermanent()}）→ 不再重试,直接死信；</li>
 *   <li>任务年龄超过验证码 TTL → 发送已无意义（用户收到即过期码）,弃投进死信；</li>
 *   <li>终态失败删除已存的码,用户重发窗口一到即可再次受理,不留死码占位。</li>
 * </ul>
 *
 * <p>并发以信号量约束（保护渠道配额）,每任务一个虚拟线程,退避 sleep 零成本。
 * 崩溃恢复:未 ACK 任务由任一实例经 pending 认领重投（{@code claimStale}）。
 */
@Slf4j
@Component
public class SmsSendWorker implements SmartLifecycle {

    /** 单次拉取批量与阻塞时长:小批量 + 短阻塞,停机响应快且不空转。 */
    private static final int READ_BATCH = 16;
    private static final Duration READ_BLOCK = Duration.ofSeconds(2);
    /** pending 认领:空闲超过该时长视为持有者已挂。 */
    private static final Duration CLAIM_MIN_IDLE = Duration.ofSeconds(90);
    private static final Duration CLAIM_INTERVAL = Duration.ofSeconds(30);

    private final SmsSendOutbox outbox;
    private final SmsService smsService;
    private final SmsChannelRouter channelRouter;
    private final SmsCodeProperties properties;
    private final SmsSendLogRecorder logRecorder;
    private final MeterRegistry meterRegistry;
    private final String consumerName;

    private volatile boolean running;
    private Thread dispatcher;
    private Semaphore concurrency;

    public SmsSendWorker(SmsSendOutbox outbox,
                         SmsService smsService,
                         SmsChannelRouter channelRouter,
                         SmsCodeProperties properties,
                         SmsSendLogRecorder logRecorder,
                         ObjectProvider<MeterRegistry> meterRegistry) {
        this.outbox = outbox;
        this.smsService = smsService;
        this.channelRouter = channelRouter;
        this.properties = properties;
        this.logRecorder = logRecorder;
        this.meterRegistry = meterRegistry.getIfAvailable();
        this.consumerName = ManagementFactory.getRuntimeMXBean().getName();
    }

    @Override
    public void start() {
        concurrency = new Semaphore(Math.max(1, properties.getSend().getConcurrency()));
        running = true;
        dispatcher = Thread.ofVirtual().name("sms-send-dispatcher").start(this::dispatchLoop);
        log.info("短信投递 worker 启动: consumer={}, concurrency={}",
                consumerName, properties.getSend().getConcurrency());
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
                List<MapRecord<String, Object, Object>> batch = outbox.read(consumerName, READ_BATCH, READ_BLOCK);
                for (MapRecord<String, Object, Object> record : batch) {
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
                    log.error("短信投递调度循环异常,2 秒后继续: {}", e.getMessage(), e);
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
        Thread.ofVirtual().name("sms-send-task").start(() -> {
            try {
                process(record);
            } catch (Exception e) {
                // 兜底:process 内已覆盖预期失败路径,此处只挡意外,任务留在 pending 等认领重投
                log.error("短信投递任务未预期异常: recordId={}, err={}", record.getId(), e.getMessage(), e);
            } finally {
                concurrency.release();
            }
        });
    }

    private void process(MapRecord<String, Object, Object> record) {
        String taskId = outbox.taskId(record);
        String phone = outbox.phone(record);
        String masked = maskPhone(phone);
        long age = System.currentTimeMillis() - outbox.enqueuedAtMillis(record);
        Duration codeTtl = properties.getTtl();

        if (age > codeTtl.toMillis()) {
            log.warn("短信任务过期弃投: event=auth.sms action=deliver status=expired taskId={} phone={} ageMs={}",
                    taskId, masked, age);
            logRecorder.terminal(taskId, SmsSendStatus.EXPIRED, 0, "expired", "任务积压超过验证码 TTL");
            finish(record, taskId, masked, "expired", "任务积压超过验证码 TTL");
            return;
        }

        // 码只生成一次:多轮重试发同一个码——「超时但实际已送达」时用户手里的码仍可校验
        String code = smsService.generateAndStore(phone, outbox.clientIp(record), outbox.deviceId(record));
        long validMinutes = Math.max(1, codeTtl.toMinutes());

        int maxAttempts = Math.max(1, properties.getSend().getMaxAttempts());
        Duration backoff = properties.getSend().getRetryBackoff();
        SmsChannelException last = null;

        int attempt = 1;
        for (; attempt <= maxAttempts && running; attempt++) {
            try {
                String channel = channelRouter.send(phone, code, validMinutes);
                log.info("短信投递成功: event=auth.sms action=deliver status=success taskId={} phone={} channel={} attempt={}",
                        taskId, masked, channel, attempt);
                count("delivered");
                logRecorder.sent(taskId, channel, attempt);
                outbox.ack(record.getId());
                return;
            } catch (SmsChannelException e) {
                last = e;
                log.warn("短信投递第 {} 轮失败: event=auth.sms action=deliver status=retrying taskId={} phone={} permanent={} reason={}",
                        attempt, taskId, masked, e.isPermanent(), e.getMessage());
                if (e.isPermanent() || attempt >= maxAttempts) {
                    break;
                }
                sleepQuietly(backoffFor(backoff, attempt));
            }
        }

        // 终态失败:删码防「码存在但永远不会到达」,用户重发窗口一到即可重新受理
        smsService.deleteCode(phone);
        String reason = last != null ? last.getMessage() : "unknown";
        int usedAttempts = Math.min(attempt, maxAttempts);
        log.error("短信投递终态失败: event=auth.sms action=deliver status=dead taskId={} phone={} reason={}",
                taskId, masked, reason);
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

    /** 手机号脱敏（日志/死信用）：前 3 后 4 保留。 */
    public static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private void count(String outcome) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder("auth.sms.send")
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
