package com.xy.lucky.message.message.offline;

import com.xy.lucky.utils.json.JacksonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于 Redis List 的离线消息实现，按用户维度存储并在补发时读取。
 *
 * <p>拉取必须是非破坏性的：Redis 是数据库不可用时的最后兜底，如果 pull 先删除、进程随后在
 * 写入 Outbox 前崩溃，消息将永久丢失。记录只在客户端 ACK 后按 messageId 删除；ACK 前允许重复
 * 补投，由 messageId 幂等吸收，提供 at-least-once 而不是有丢失窗口的 at-most-once。</p>
 */
@Service
@RequiredArgsConstructor
public class RedisOfflineMessageService implements OfflineMessageService {

    private static final String OFFLINE_KEY_PREFIX = "im:offline:message:";
    private static final Duration OFFLINE_TTL = Duration.ofDays(1);
    private static final int MAX_PULL_LIMIT = 500;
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
                    // store 使用 LPUSH，List 头部最新；补投必须反转为最旧优先，维持会话顺序。
                    + "local oldestFirst = {}\n"
                    + "for i = #newestFirst, 1, -1 do\n"
                    + "  table.insert(oldestFirst, newestFirst[i])\n"
                    + "end\n"
                    + "return oldestFirst",
            List.class
    );

    /**
     * 按业务 messageId 删除 ACK 的记录。用字符串模式提取而不经 cjson number，避免雪花 ID
     * 超过 Lua double 的 53 位精度后被舍入、导致 ACK 清不掉正确记录。
     */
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

    // 必须用 StringRedisTemplate：脚本数值入参走 value 序列化器，GenericJackson2Json 会把 "500" 加引号，
    // 导致 Lua tonumber(ARGV[1]) 返回 nil、脚本早退返回空 —— pull 永远拉不到消息也不删除。
    // 与 SessionSequenceRedis 同款（全 String 序列化，入参原样传递）。
    private final StringRedisTemplate redisTemplate;

    /**
     * 将离线消息写入用户对应的 Redis List，并刷新过期时间。
     *
     * @param userId 用户 ID
     * @param record 离线消息记录
     */
    @Override
    public void store(String userId, OfflineMessageRecord record) {
        if (!StringUtils.hasText(userId) || record == null) {
            return;
        }
        String key = buildKey(userId);
        redisTemplate.opsForList().leftPush(key, JacksonUtils.toJSONString(record));
        redisTemplate.expire(key, OFFLINE_TTL);
    }

    /**
     * 按先进先出的顺序拉取离线消息。拉取不删除，直到客户端 ACK 才移除。
     *
     * @param userId 用户 ID
     * @param max    最大拉取数量
     * @return 拉取到的离线消息列表
     */
    @Override
    public List<OfflineMessageRecord> pull(String userId, int max) {
        List<OfflineMessageRecord> records = new ArrayList<>();
        if (!StringUtils.hasText(userId) || max <= 0) {
            return records;
        }
        int pullLimit = Math.min(MAX_PULL_LIMIT, max);
        String key = buildKey(userId);
        List<?> values = redisTemplate.execute(BATCH_PULL_SCRIPT, List.of(key), String.valueOf(pullLimit));
        if (values == null || values.isEmpty()) {
            return records;
        }
        for (Object value : values) {
            addIfValidRecord(records, value);
        }
        return records;
    }

    @Override
    public void acknowledgeDelivered(String userId, String messageId) {
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(messageId)) {
            return;
        }
        redisTemplate.execute(ACK_SCRIPT, List.of(buildKey(userId)), messageId.trim());
    }

    /**
     * 仅在反序列化成功时写入结果，避免脏数据中断补发链路。
     */
    private void addIfValidRecord(List<OfflineMessageRecord> records, Object value) {
        OfflineMessageRecord record = JacksonUtils.parseObject(value, OfflineMessageRecord.class);
        if (record != null) {
            records.add(record);
        }
    }

    private String buildKey(String userId) {
        return OFFLINE_KEY_PREFIX + userId;
    }
}
