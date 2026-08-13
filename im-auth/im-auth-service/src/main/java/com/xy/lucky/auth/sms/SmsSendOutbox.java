package com.xy.lucky.auth.sms;

import com.xy.lucky.crypto.core.crypto.core.CryptoExecutor;
import com.xy.lucky.crypto.core.crypto.domain.CryptoMode;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 短信发送 Outbox（Redis Stream）：主链路只「受理」，发送动作由后台投递完成。
 *
 * <p>文章级同步调供应商的问题在生产是真实的：供应商 RT 抖动直接放大登录入口延迟、
 * 失败重试占满请求线程。受理/投递分离后，主链路 RT 与供应商解耦，失败由后台按边界重试。
 *
 * <p><b>为什么是 Redis Stream 而不是 MySQL Outbox / MQ</b>——注意上下文：im-auth 无本地库，
 * Redis 是其既有主存储；Stream + 消费组天然支持多实例竞争消费与 pending 认领（进程崩溃后
 * 未 ACK 的任务可被回收重投），可靠性语义正是 Outbox 要的那件事，且不引入新基建。
 *
 * <p><b>投递语义</b>：至少一次。发送成功与 ACK 之间进程崩溃会产生小概率重复短信——
 * 分布式发送不存在严格 exactly-once，重复一条验证码短信业务无害（码本身幂等），刻意不为
 * 此加协调开销。任务里手机号经 AES 加密（{@link CryptoExecutor}），验证码<b>不入队</b>：
 * 码由投递侧生成，明文只存在于发送瞬间的内存与短信通道里，Redis 中永远只有 HMAC。
 */
@Slf4j
@Component
public class SmsSendOutbox {

    static final String STREAM_KEY = "im:auth:sms:outbox";
    static final String DLQ_KEY = "im:auth:sms:outbox:dlq";
    static final String GROUP = "im-auth";

    private static final String FIELD_TASK_ID = "tid";
    private static final String FIELD_PHONE_CIPHER = "p";
    private static final String FIELD_DEVICE = "d";
    private static final String FIELD_IP = "ip";
    private static final String FIELD_ENQUEUED_AT = "ts";

    /** 流长度护栏：正常消费下流应接近空,MAXLEN 只防异常堆积把 Redis 吃穿。 */
    private static final long STREAM_MAX_LEN = 100_000;
    private static final long DLQ_MAX_LEN = 10_000;

    private final StringRedisTemplate redisTemplate;
    private final CryptoExecutor cryptoExecutor;
    private final MeterRegistry meterRegistry;

    public SmsSendOutbox(StringRedisTemplate redisTemplate,
                         CryptoExecutor cryptoExecutor,
                         ObjectProvider<MeterRegistry> meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.cryptoExecutor = cryptoExecutor;
        this.meterRegistry = meterRegistry.getIfAvailable();
    }

    @PostConstruct
    void init() {
        ensureGroup();
        if (meterRegistry != null) {
            Gauge.builder("auth.sms.outbox.pending", this, o -> o.streamLength())
                    .description("SMS outbox stream length (accepted but not yet delivered)")
                    .register(meterRegistry);
        }
    }

    /** 消费组幂等创建（BUSYGROUP 即已存在,忽略）。 */
    private void ensureGroup() {
        try {
            redisTemplate.opsForStream().createGroup(STREAM_KEY, ReadOffset.from("0"), GROUP);
        } catch (Exception e) {
            if (e.getMessage() == null || !e.getMessage().contains("BUSYGROUP")) {
                log.warn("短信 outbox 消费组创建失败(启动后首次消费前会重试): {}", e.getMessage());
            }
        }
    }

    /**
     * 受理一条发送任务。入队失败向上抛出——绝不把「没准备好发送」伪装成「已受理」。
     *
     * @return 任务 ID（审计主线索,贯穿受理/投递/成败日志）
     */
    public String enqueue(String phone, String deviceId, String clientIp) {
        String taskId = UUID.randomUUID().toString();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(FIELD_TASK_ID, taskId);
        fields.put(FIELD_PHONE_CIPHER, encryptPhone(phone));
        fields.put(FIELD_DEVICE, deviceId == null ? "" : deviceId);
        fields.put(FIELD_IP, clientIp == null ? "" : clientIp);
        fields.put(FIELD_ENQUEUED_AT, String.valueOf(System.currentTimeMillis()));

        redisTemplate.opsForStream().add(
                StreamRecords.newRecord().in(STREAM_KEY).ofMap(fields));
        redisTemplate.opsForStream().trim(STREAM_KEY, STREAM_MAX_LEN, true);
        return taskId;
    }

    /** 以消费组身份读一批任务（阻塞至多 block 时长）。 */
    public List<MapRecord<String, Object, Object>> read(String consumerName, int count, Duration block) {
        try {
            return redisTemplate.opsForStream().read(
                    Consumer.from(GROUP, consumerName),
                    StreamReadOptions.empty().count(count).block(block),
                    StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()));
        } catch (Exception e) {
            // 组不存在(Redis 清库/首启竞态)→ 重建后由下轮读取接续
            ensureGroup();
            log.warn("短信 outbox 读取失败,已尝试重建消费组: {}", e.getMessage());
            return List.of();
        }
    }

    /** 认领已挂实例遗留的 pending 任务（空闲超过 minIdle 的重投给当前消费者）。 */
    public List<MapRecord<String, Object, Object>> claimStale(String consumerName, Duration minIdle, int count) {
        try {
            PendingMessages pending = redisTemplate.opsForStream()
                    .pending(STREAM_KEY, GROUP, Range.unbounded(), count);
            List<RecordId> staleIds = pending.stream()
                    .filter(p -> p.getElapsedTimeSinceLastDelivery().compareTo(minIdle) >= 0)
                    .map(PendingMessage::getId)
                    .toList();
            if (staleIds.isEmpty()) {
                return List.of();
            }
            return redisTemplate.opsForStream().claim(
                    STREAM_KEY, GROUP, consumerName, minIdle, staleIds.toArray(new RecordId[0]));
        } catch (Exception e) {
            log.warn("短信 outbox pending 认领失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 任务终态（成功或死信后）确认并删除,流保持贴地。 */
    public void ack(RecordId recordId) {
        redisTemplate.opsForStream().acknowledge(STREAM_KEY, GROUP, recordId);
        redisTemplate.opsForStream().delete(STREAM_KEY, recordId);
    }

    /** 终态失败进死信流（保留脱敏上下文供人工补偿/排障,不留手机号明文）。 */
    public void deadLetter(String taskId, String phoneMasked, String reason) {
        Map<String, String> fields = Map.of(
                FIELD_TASK_ID, taskId,
                "phone", phoneMasked,
                "reason", reason == null ? "" : reason,
                FIELD_ENQUEUED_AT, String.valueOf(System.currentTimeMillis()));
        redisTemplate.opsForStream().add(StreamRecords.newRecord().in(DLQ_KEY).ofMap(fields));
        redisTemplate.opsForStream().trim(DLQ_KEY, DLQ_MAX_LEN, true);
    }

    // ==================== 任务字段解码 ====================

    public String taskId(MapRecord<String, Object, Object> record) {
        return field(record, FIELD_TASK_ID);
    }

    public String phone(MapRecord<String, Object, Object> record) {
        return decryptPhone(field(record, FIELD_PHONE_CIPHER));
    }

    public String deviceId(MapRecord<String, Object, Object> record) {
        return field(record, FIELD_DEVICE);
    }

    public String clientIp(MapRecord<String, Object, Object> record) {
        return field(record, FIELD_IP);
    }

    public long enqueuedAtMillis(MapRecord<String, Object, Object> record) {
        try {
            return Long.parseLong(field(record, FIELD_ENQUEUED_AT));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static String field(MapRecord<String, Object, Object> record, String name) {
        Object value = record.getValue().get(name);
        return value == null ? "" : value.toString();
    }

    private String encryptPhone(String phone) {
        try {
            return cryptoExecutor.encrypt(phone, CryptoMode.AES);
        } catch (Exception e) {
            throw new IllegalStateException("短信任务手机号加密失败(检查 AES 密钥配置)", e);
        }
    }

    private String decryptPhone(String cipher) {
        try {
            return cryptoExecutor.decrypt(cipher, CryptoMode.AES);
        } catch (Exception e) {
            throw new IllegalStateException("短信任务手机号解密失败", e);
        }
    }

    private double streamLength() {
        try {
            Long size = redisTemplate.opsForStream().size(STREAM_KEY);
            return size == null ? 0 : size;
        } catch (Exception e) {
            return -1;
        }
    }
}
