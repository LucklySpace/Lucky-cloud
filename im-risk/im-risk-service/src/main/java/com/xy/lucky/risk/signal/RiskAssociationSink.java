package com.xy.lucky.risk.signal;

import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

/**
 * 将设备、IP、账号、群之间的关系异步固化。关系只作为风险特征，绝不单独产生封禁动作。
 */
@Slf4j
@Component
public class RiskAssociationSink {

    private static final String UPSERT_SQL = """
            INSERT INTO im_risk_association
                (source_type, source_key, target_type, target_key, first_seen, last_seen, event_count)
            VALUES (?, ?, ?, ?, ?, ?, 1)
            ON CONFLICT (source_type, source_key, target_type, target_key)
            DO UPDATE SET last_seen = GREATEST(im_risk_association.last_seen, EXCLUDED.last_seen),
                          event_count = im_risk_association.event_count + 1
            """;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final RiskProperties properties;
    private final ArrayBlockingQueue<RiskAssociationEvent> queue;
    private final Counter droppedCounter;
    private final Counter failedCounter;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicLong nextErrorLogAt = new AtomicLong();
    private Thread worker;

    public RiskAssociationSink(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager,
                               RiskProperties properties, MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.properties = properties;
        this.queue = new ArrayBlockingQueue<>(properties.auditQueueCapacity());
        this.droppedCounter = Counter.builder("im.risk.association.dropped").register(meterRegistry);
        this.failedCounter = Counter.builder("im.risk.association.write.failed").register(meterRegistry);
    }

    @PostConstruct
    void start() {
        running.set(true);
        worker = Thread.ofPlatform().name("risk-association-writer").daemon(true).start(this::run);
    }

    public void publish(RiskCheckCommand command) {
        RiskSubject subject = command.subject();
        if (subject.userId() == null || !hasAssociation(subject)) {
            return;
        }
        long occurredAt = command.occurredAtEpochMillis() > 0
                ? command.occurredAtEpochMillis() : System.currentTimeMillis();
        if (!queue.offer(new RiskAssociationEvent(command.scene(), subject, occurredAt))) {
            droppedCounter.increment();
        }
    }

    private void run() {
        List<RiskAssociationEvent> batch = new ArrayList<>(properties.auditBatchSize());
        while (running.get() || !queue.isEmpty()) {
            try {
                RiskAssociationEvent first = queue.poll(properties.auditFlushInterval().toMillis(), TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.add(first);
                queue.drainTo(batch, properties.auditBatchSize() - 1);
                write(batch);
            } catch (InterruptedException exception) {
                Thread.interrupted();
            } catch (RuntimeException exception) {
                failedCounter.increment(batch.size());
                requeue(batch);
                logWriteFailure(exception, batch.size());
                LockSupport.parkNanos(TimeUnit.SECONDS.toNanos(1));
            } finally {
                batch.clear();
            }
        }
    }

    private void write(List<RiskAssociationEvent> events) {
        List<Association> associations = new ArrayList<>(events.size() * 3);
        for (RiskAssociationEvent event : events) {
            addAssociations(event, associations);
        }
        if (associations.isEmpty()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> jdbcTemplate.batchUpdate(
                UPSERT_SQL, associations, properties.auditBatchSize() * 3, (statement, link) -> {
                    statement.setString(1, link.sourceType());
                    statement.setString(2, link.sourceKey());
                    statement.setString(3, link.targetType());
                    statement.setString(4, link.targetKey());
                    Timestamp timestamp = Timestamp.from(Instant.ofEpochMilli(link.occurredAtEpochMillis()));
                    statement.setTimestamp(5, timestamp);
                    statement.setTimestamp(6, timestamp);
                }));
    }

    private void requeue(List<RiskAssociationEvent> batch) {
        for (RiskAssociationEvent event : batch) {
            if (!queue.offer(event)) {
                droppedCounter.increment();
            }
        }
    }

    private void logWriteFailure(RuntimeException exception, int batchSize) {
        long now = System.nanoTime();
        long next = nextErrorLogAt.get();
        if (now >= next && nextErrorLogAt.compareAndSet(next, now + TimeUnit.SECONDS.toNanos(30))) {
            log.error("风险关系信号批量写入失败，已回队列等待重试: batchSize={}", batchSize, exception);
        }
    }

    private static void addAssociations(RiskAssociationEvent event, List<Association> target) {
        RiskSubject subject = event.subject();
        String userKey = String.valueOf(subject.userId());
        add(target, "DEVICE", subject.deviceId(), "USER", userKey, event.occurredAtEpochMillis());
        add(target, "IP", subject.ip(), "USER", userKey, event.occurredAtEpochMillis());
        String targetId = subject.targetId();
        if (targetId == null || targetId.isBlank()) {
            return;
        }
        if (targetId.startsWith("group:")) {
            add(target, "USER", userKey, "GROUP", targetId.substring(6), event.occurredAtEpochMillis());
        } else if (targetId.startsWith("user:")) {
            add(target, "USER", userKey, "USER", targetId.substring(5), event.occurredAtEpochMillis());
        } else if (event.scene() == RiskScene.MESSAGE_SEND || event.scene() == RiskScene.FRIEND_REQUEST) {
            add(target, "USER", userKey, "USER", targetId, event.occurredAtEpochMillis());
        }
    }

    private static void add(List<Association> target, String sourceType, String sourceKey,
                            String targetType, String targetKey, long occurredAt) {
        if (sourceKey != null && !sourceKey.isBlank() && targetKey != null && !targetKey.isBlank()
                && !(sourceType.equals(targetType) && sourceKey.equals(targetKey))) {
            target.add(new Association(sourceType, sourceKey, targetType, targetKey, occurredAt));
        }
    }

    private static boolean hasAssociation(RiskSubject subject) {
        return hasText(subject.deviceId()) || hasText(subject.ip()) || hasText(subject.targetId());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @PreDestroy
    void stop() throws InterruptedException {
        running.set(false);
        if (worker != null) {
            worker.interrupt();
            worker.join(3_000);
        }
    }

    private record Association(String sourceType, String sourceKey, String targetType, String targetKey,
                               long occurredAtEpochMillis) {
    }
}
