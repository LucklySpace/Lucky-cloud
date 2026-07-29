package com.xy.lucky.message.message.offline;

import com.xy.lucky.utils.json.JacksonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于 Redis List 的「离线/同步队列」原语（按任意 key 操作），被 per-user 的 {@link RedisOfflineMessageService}
 * 与 per-device 的 {@code DeviceSyncStore} 共用，作为这套微妙正确性的<b>单一实现来源</b>。
 *
 * <p>正确性要点（改动前必读）：
 * <ul>
 *   <li>必须用 {@link StringRedisTemplate}：脚本数值入参走 value 序列化器，{@code GenericJackson2Json} 会把
 *       {@code "500"} 加引号 → Lua {@code tonumber(ARGV[1])} 返回 nil、脚本早退空返回 → 永远拉不到也删不掉。</li>
 *   <li>拉取<b>非破坏性</b>：Redis 是 DB 不可用时的最后兜底；若 pull 先删、随后写 Outbox 前崩溃则永久丢失。
 *       记录只在客户端 ACK 后按 {@code messageId} 删除，ACK 前允许重复补投由 messageId 幂等吸收（at-least-once）。</li>
 *   <li>store 用 {@code LPUSH}（头部最新）；pull 取尾部 N 条并<b>反转为最旧优先</b>，维持会话顺序。</li>
 *   <li>ACK 按 messageId <b>字符串正则</b>提取，避免雪花 ID 超过 Lua double 53 位精度被舍入、删错记录。</li>
 * </ul>
 */
final class OfflineRedisQueue {

    private OfflineRedisQueue() {
    }

    static final int MAX_PULL_LIMIT = 500;

    private static final DefaultRedisScript<List> BATCH_PULL_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1]\n"
                    + "local cnt = tonumber(ARGV[1])\n"
                    + "if not cnt or cnt <= 0 then\n"
                    + "  return {}\n"
                    + "end\n"
                    + "local size = redis.call('LLEN', key)\n"
                    + "if size <= 0 then\n"
                    + "  return {}\n"
                    + "end\n"
                    + "if cnt > size then\n"
                    + "  cnt = size\n"
                    + "end\n"
                    + "local startIdx = size - cnt\n"
                    + "local newestFirst = redis.call('LRANGE', key, startIdx, size - 1)\n"
                    + "local oldestFirst = {}\n"
                    + "for i = #newestFirst, 1, -1 do\n"
                    + "  table.insert(oldestFirst, newestFirst[i])\n"
                    + "end\n"
                    + "return oldestFirst",
            List.class
    );

    private static final DefaultRedisScript<Long> ACK_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1]\n"
                    + "local target = ARGV[1]\n"
                    + "local values = redis.call('LRANGE', key, 0, -1)\n"
                    + "local removed = 0\n"
                    + "for _, raw in ipairs(values) do\n"
                    + "  local encoded = string.match(raw, '\"messageId\"%s*:%s*\"([^\"]+)\"')\n"
                    + "  if not encoded then\n"
                    + "    encoded = string.match(raw, '\"messageId\"%s*:%s*([%-0-9]+)')\n"
                    + "  end\n"
                    + "  if encoded == target then\n"
                    + "    removed = removed + redis.call('LREM', key, 0, raw)\n"
                    + "  end\n"
                    + "end\n"
                    + "return removed",
            Long.class
    );

    /** LPUSH 记录 + 刷新 TTL。 */
    static void store(StringRedisTemplate redisTemplate, String key, OfflineMessageRecord record, Duration ttl) {
        redisTemplate.opsForList().leftPush(key, JacksonUtils.toJSONString(record));
        redisTemplate.expire(key, ttl);
    }

    /** 最旧优先、非破坏性拉取至多 max 条（上限 {@link #MAX_PULL_LIMIT}）。 */
    static List<OfflineMessageRecord> pull(StringRedisTemplate redisTemplate, String key, int max) {
        List<OfflineMessageRecord> records = new ArrayList<>();
        if (max <= 0) {
            return records;
        }
        int pullLimit = Math.min(MAX_PULL_LIMIT, max);
        List<?> values = redisTemplate.execute(BATCH_PULL_SCRIPT, List.of(key), String.valueOf(pullLimit));
        if (values == null || values.isEmpty()) {
            return records;
        }
        for (Object value : values) {
            OfflineMessageRecord record = JacksonUtils.parseObject(value, OfflineMessageRecord.class);
            if (record != null) {
                records.add(record);
            }
        }
        return records;
    }

    /** 按业务 messageId 删除已 ACK 记录。 */
    static void ackByMessageId(StringRedisTemplate redisTemplate, String key, String messageId) {
        redisTemplate.execute(ACK_SCRIPT, List.of(key), messageId.trim());
    }
}
