package com.xy.lucky.message.repository;

import com.xy.lucky.message.config.MessageArchiveProperties;
import com.xy.lucky.message.utils.RedisUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 关档模式下的发送幂等存储（替代消息表 {@code (from_id, message_temp_id)} 唯一约束）。
 * <p>
 * 键 {@code im:msg:dedup:{fromId}:{tempId}} → {@link Snapshot} 编码串；{@code SETNX + TTL} 原子占位。
 * 快照只保存回填幂等命中 DTO 所需的字段（对齐 {@code MessageServiceImpl#fillXxxFromExisting}）。
 * 存 String 编码而非对象，避免 RedisTemplate 序列化器对大雪花 Long 的类型/精度歧义。
 * <p>
 * 与客户端 {@code messageId} 主键 upsert 去重叠加为双保险（at-least-once by design）。
 */
@Component
@RequiredArgsConstructor
public class SendDedupStore {

    private static final String KEY_PREFIX = "im:msg:dedup:";

    private final RedisUtil redisUtil;
    private final MessageArchiveProperties archiveProperties;

    /** 发送幂等快照。{@code messageTimeEpochMs}/{@code sessionId} 可空（前者用于回填、后者仅日志）。 */
    public record Snapshot(long messageId, long sequence, Long messageTimeEpochMs, Long sessionId) {

        String encode() {
            return messageId + ":" + sequence + ":" + nullToEmpty(messageTimeEpochMs) + ":" + nullToEmpty(sessionId);
        }

        static Snapshot decode(String raw) {
            // limit=-1 保留尾部空字段
            String[] p = raw.split(":", -1);
            return new Snapshot(Long.parseLong(p[0]), Long.parseLong(p[1]),
                    p[2].isEmpty() ? null : Long.valueOf(p[2]),
                    p[3].isEmpty() ? null : Long.valueOf(p[3]));
        }

        private static String nullToEmpty(Long v) {
            return v == null ? "" : v.toString();
        }
    }

    /** 预留：新消息返回 {@code true}；已占用（重复发送）返回 {@code false}（幂等命中）。 */
    public boolean reserve(long fromId, String tempId, Snapshot snapshot) {
        return redisUtil.setIfAbsent(key(fromId, tempId), snapshot.encode(), archiveProperties.getDedupWindowSeconds());
    }

    /** 查已占位的快照（幂等前置读）；无则 {@code null}。 */
    public Snapshot find(long fromId, String tempId) {
        Object raw = redisUtil.get(key(fromId, tempId));
        return raw == null ? null : Snapshot.decode(raw.toString());
    }

    private String key(long fromId, String tempId) {
        return KEY_PREFIX + fromId + ":" + tempId;
    }
}
