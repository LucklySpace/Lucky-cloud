package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.security.AesGcmCipher;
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
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 短信发送 Outbox（Redis Stream）：通知中心只「受理」，发送动作由 {@link SmsDeliveryWorker} 后台完成。
 *
 * <p><b>投递语义</b>：至少一次。发送成功与 ACK 之间进程崩溃会产生小概率重复短信——
 * 分布式发送不存在严格 exactly-once，重复一条通知短信业务无害，刻意不为此加协调开销。
 *
 * <p><b>载荷加密</b>：手机号 / 正文 / 变量（含验证码这类敏感值）合成一个 JSON 经 AES-GCM 加密后入队
 * （{@link AesGcmCipher}），Redis 中不落明文；任务 ID / 入队时间 / 时效明文存放供调度。
 * 密钥缺省为空：渠道启用且加密开启时启动即失败（对齐推送 token 密钥惯例），绝不静默明文。
 */
@Slf4j
@Component
public class SmsOutbox {

    static final String STREAM_KEY = "im:push:sms:outbox";
    static final String DLQ_KEY = "im:push:sms:outbox:dlq";
    static final String GROUP = "im-push";

    private static final String FIELD_TASK_ID = "tid";
    private static final String FIELD_PAYLOAD = "p";
    private static final String FIELD_ENQUEUED_AT = "ts";
    private static final String FIELD_EXPIRES_AT = "exp";
    private static final String CIPHER_PREFIX = "enc:v1:";

    /** 流长度护栏：正常消费下流应接近空,MAXLEN 只防异常堆积把 Redis 吃穿。 */
    private static final long STREAM_MAX_LEN = 100_000;
    private static final long DLQ_MAX_LEN = 10_000;

    private final StringRedisTemplate redisTemplate;
    private final SmsChannelProperties properties;
    private final MeterRegistry meterRegistry;
    private final ObjectMapper mapper = JsonMapper.builder().build();

    public SmsOutbox(StringRedisTemplate redisTemplate,
                     SmsChannelProperties properties,
                     ObjectProvider<MeterRegistry> meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.meterRegistry = meterRegistry.getIfAvailable();
    }

    /**
     * 任务载荷（加密单元）。
     *
     * @param phone        原始手机号（归一化在投递侧做，受理只校验非空）
     * @param templateCode 通知模板 code
     * @param text         渲染后的正文
     * @param variables    模板变量
     */
    public record Payload(String phone, String templateCode, String text, Map<String, String> variables) {
    }

    /** 出队任务：明文调度字段 + 解密后的载荷。 */
    public record Task(RecordId recordId, String taskId, long enqueuedAtMillis, long expiresAtMillis, Payload payload) {
    }

    @PostConstruct
    void init() {
        if (properties.isEnabled() && properties.getOutbox().isCryptoEnabled()
                && !StringUtils.hasText(properties.getOutbox().getCryptoKey())) {
            throw new IllegalStateException("短信渠道已启用且开启了 outbox 载荷加密，但未配置密钥："
                    + "请设置 lucky.im.notify.sms.outbox.crypto-key（环境变量 IM_NOTIFY_SMS_OUTBOX_CRYPTO_KEY）；"
                    + "如确实不需要加密存储，请显式关闭 lucky.im.notify.sms.outbox.crypto-enabled");
        }
        if (properties.isEnabled()) {
            ensureGroup();
        }
        if (meterRegistry != null) {
            Gauge.builder("notify.sms.outbox.pending", this, o -> o.streamLength())
                    .description("SMS outbox stream length (accepted but not yet delivered)")
                    .register(meterRegistry);
        }
    }

    /** 消费组幂等创建（BUSYGROUP 即已存在,忽略；Spring 会把它包成「Error in execution」,须沿 cause 链找）。 */
    private void ensureGroup() {
        try {
            redisTemplate.opsForStream().createGroup(STREAM_KEY, ReadOffset.from("0"), GROUP);
        } catch (Exception e) {
            if (!isBusyGroup(e)) {
                log.warn("event=notify.sms.outbox action=create-group status=failed err={}", e.toString());
            }
        }
    }

    private static boolean isBusyGroup(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains("BUSYGROUP")) {
                return true;
            }
        }
        return false;
    }

    /** 生成任务 ID（审计主线索,贯穿受理/投递/成败日志与 im_sms_send_log.task_id）。 */
    public static String newTaskId() {
        return UUID.randomUUID().toString();
    }

    /**
     * 受理一条发送任务。入队失败向上抛出——绝不把「没准备好发送」伪装成「已受理」。
     *
     * @param taskId 调用方先行生成（{@link #newTaskId()}），以便在入队<b>之前</b>落 ACCEPTED 审计——
     *               否则 worker 的 SENT 回写可能抢在受理插入之前落空
     * @param maxAge 投递时效：入队起超过该时长仍未投出即弃投
     */
    public void enqueue(String taskId, Payload payload, Duration maxAge) {
        long now = System.currentTimeMillis();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(FIELD_TASK_ID, taskId);
        fields.put(FIELD_PAYLOAD, encode(payload));
        fields.put(FIELD_ENQUEUED_AT, String.valueOf(now));
        fields.put(FIELD_EXPIRES_AT, String.valueOf(now + maxAge.toMillis()));

        redisTemplate.opsForStream().add(StreamRecords.newRecord().in(STREAM_KEY).ofMap(fields));
        redisTemplate.opsForStream().trim(STREAM_KEY, STREAM_MAX_LEN, true);
    }

    /** 以消费组身份读一批任务（阻塞至多 block 时长）。 */
    public List<MapRecord<String, Object, Object>> read(String consumerName, int count, Duration block) {
        try {
            List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream().read(
                    Consumer.from(GROUP, consumerName),
                    StreamReadOptions.empty().count(count).block(block),
                    StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()));
            return records == null ? List.of() : records;
        } catch (Exception e) {
            // 组不存在(Redis 清库/首启竞态)→ 重建后由下轮读取接续
            ensureGroup();
            log.warn("event=notify.sms.outbox action=read status=failed err={}", e.getMessage());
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
            log.warn("event=notify.sms.outbox action=claim status=failed err={}", e.getMessage());
            return List.of();
        }
    }

    /** 任务终态（成功或死信后）确认并删除,流保持贴地。 */
    public void ack(RecordId recordId) {
        redisTemplate.opsForStream().acknowledge(STREAM_KEY, GROUP, recordId);
        redisTemplate.opsForStream().delete(STREAM_KEY, recordId);
    }

    /** 终态失败进死信流（保留脱敏上下文供人工补偿/排障,不留手机号明文与正文）。 */
    public void deadLetter(String taskId, String phoneMasked, String reason) {
        Map<String, String> fields = Map.of(
                FIELD_TASK_ID, taskId,
                "phone", phoneMasked,
                "reason", reason == null ? "" : reason,
                FIELD_ENQUEUED_AT, String.valueOf(System.currentTimeMillis()));
        redisTemplate.opsForStream().add(StreamRecords.newRecord().in(DLQ_KEY).ofMap(fields));
        redisTemplate.opsForStream().trim(DLQ_KEY, DLQ_MAX_LEN, true);
    }

    /**
     * 解码一条流记录。载荷解密失败抛 {@link IllegalStateException}（密钥轮换后遗留的旧任务/被篡改）——
     * 调用方应把它当作确定性失败进死信，而不是无限重投。
     */
    public Task decode(MapRecord<String, Object, Object> record) {
        return new Task(record.getId(), field(record, FIELD_TASK_ID),
                parseLong(field(record, FIELD_ENQUEUED_AT)), parseLong(field(record, FIELD_EXPIRES_AT)),
                decodePayload(field(record, FIELD_PAYLOAD)));
    }

    // ==================== 载荷编解码 ====================

    private String encode(Payload payload) {
        String json;
        try {
            json = mapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("短信任务载荷序列化失败", e);
        }
        if (!properties.getOutbox().isCryptoEnabled()) {
            return json;
        }
        try {
            return CIPHER_PREFIX + AesGcmCipher.encrypt(cryptoKey(), json);
        } catch (Exception e) {
            throw new IllegalStateException("短信任务载荷加密失败(检查 outbox.crypto-key 配置)", e);
        }
    }

    /** 带前缀即密文必解（不看开关：开关只管「以后怎么写」，不管「怎么读已写下的」）。 */
    private Payload decodePayload(String raw) {
        String json = raw;
        if (raw.startsWith(CIPHER_PREFIX)) {
            try {
                json = AesGcmCipher.decrypt(cryptoKey(), raw.substring(CIPHER_PREFIX.length()));
            } catch (Exception e) {
                throw new IllegalStateException("短信任务载荷解密失败: " + e.getMessage(), e);
            }
        }
        try {
            return mapper.readValue(json, Payload.class);
        } catch (Exception e) {
            throw new IllegalStateException("短信任务载荷反序列化失败", e);
        }
    }

    private String cryptoKey() {
        String key = properties.getOutbox().getCryptoKey();
        if (!StringUtils.hasText(key)) {
            throw new IllegalStateException("未配置 lucky.im.notify.sms.outbox.crypto-key，无法加解密短信任务载荷");
        }
        return key;
    }

    private static String field(MapRecord<String, Object, Object> record, String name) {
        Object value = record.getValue().get(name);
        return value == null ? "" : value.toString();
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** 流长度（已受理未投出的积压）；读取失败返回 -1。管理面与 Gauge 共用。 */
    public long pendingCount() {
        try {
            Long size = redisTemplate.opsForStream().size(STREAM_KEY);
            return size == null ? 0 : size;
        } catch (Exception e) {
            return -1;
        }
    }

    private double streamLength() {
        return pendingCount();
    }
}
