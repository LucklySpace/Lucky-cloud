package com.xy.lucky.risk.audit;

import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

@Slf4j
@Component
public class RiskAuditSink {

    private static final String INSERT_SQL = """
            INSERT INTO im_risk_event
              (event_id, scene, user_id, device_id, ip, target_id, action, risk_level,
               score, reason_code, risk_tags, matched_rule_ids, decision_micros, create_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private final JdbcTemplate jdbcTemplate;
    private final RiskProperties properties;
    private final ArrayBlockingQueue<RiskAuditEvent> queue;
    private final Counter droppedCounter;
    private final Counter writeFailedCounter;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicLong nextErrorLogAt = new AtomicLong();
    private Thread worker;

    public RiskAuditSink(JdbcTemplate jdbcTemplate, RiskProperties properties, MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.queue = new ArrayBlockingQueue<>(properties.auditQueueCapacity());
        this.droppedCounter = Counter.builder("im.risk.audit.dropped").register(meterRegistry);
        this.writeFailedCounter = Counter.builder("im.risk.audit.write.failed").register(meterRegistry);
    }

    @PostConstruct
    void start() {
        running.set(true);
        worker = Thread.ofPlatform().name("risk-audit-writer").daemon(true).start(this::run);
    }

    public void publish(RiskCheckCommand command, RiskDecision decision) {
        boolean audit = shouldAudit(decision);
        if (audit && !queue.offer(new RiskAuditEvent(command, decision, System.currentTimeMillis()))) {
            droppedCounter.increment();
        }
    }

    private boolean shouldAudit(RiskDecision decision) {
        return decision.action() != RiskAction.ALLOW
                || ThreadLocalRandom.current().nextInt(10_000) < properties.allowAuditSampleBasisPoints();
    }

    private void run() {
        List<RiskAuditEvent> batch = new ArrayList<>(properties.auditBatchSize());
        while (running.get() || !queue.isEmpty()) {
            try {
                RiskAuditEvent first = queue.poll(properties.auditFlushInterval().toMillis(), TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.add(first);
                queue.drainTo(batch, properties.auditBatchSize() - 1);
                write(batch);
            } catch (InterruptedException exception) {
                // 唤醒 poll 以响应关停；清除中断位后继续排空已受理审计。
                Thread.interrupted();
            } catch (RuntimeException exception) {
                writeFailedCounter.increment(batch.size());
                requeue(batch);
                logWriteFailure(exception, batch.size());
                LockSupport.parkNanos(TimeUnit.SECONDS.toNanos(1));
            } finally {
                batch.clear();
            }
        }
    }

    /** PostgreSQL 批写失败时回队列重试；event_id 唯一约束使部分成功后重试仍幂等。 */
    private void requeue(List<RiskAuditEvent> batch) {
        for (RiskAuditEvent event : batch) {
            if (!queue.offer(event)) {
                droppedCounter.increment();
            }
        }
    }

    private void logWriteFailure(RuntimeException exception, int batchSize) {
        long now = System.nanoTime();
        long next = nextErrorLogAt.get();
        if (now >= next && nextErrorLogAt.compareAndSet(next, now + TimeUnit.SECONDS.toNanos(30))) {
            log.error("风控审计批量写入失败，已回队列等待重试: batchSize={}", batchSize, exception);
        }
    }

    private void write(List<RiskAuditEvent> batch) {
        jdbcTemplate.batchUpdate(INSERT_SQL, batch, batch.size(), (statement, event) -> {
            RiskCheckCommand command = event.command();
            RiskDecision decision = event.decision();
            statement.setString(1, command.eventId());
            statement.setString(2, command.scene().name());
            if (command.subject().userId() == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, command.subject().userId());
            }
            statement.setString(4, command.subject().deviceId());
            statement.setString(5, command.subject().ip());
            statement.setString(6, command.subject().targetId());
            statement.setString(7, decision.action().name());
            statement.setString(8, decision.level().name());
            statement.setInt(9, decision.score());
            statement.setString(10, decision.reasonCode());
            statement.setString(11, decision.riskTags().toString());
            statement.setString(12, decision.matchedRuleIds().toString());
            statement.setLong(13, decision.elapsedMicros());
            statement.setTimestamp(14, Timestamp.from(Instant.ofEpochMilli(event.createdAtEpochMillis())));
        });
    }

    @PreDestroy
    void stop() throws InterruptedException {
        running.set(false);
        if (worker != null) {
            worker.interrupt();
            worker.join(3_000);
        }
    }
}
