package com.xy.lucky.message.message.offline;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMDeviceType.DeviceGroup;
import com.xy.lucky.core.enums.SyncSlotsStoreMode;
import com.xy.lucky.message.config.MessageSyncProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * per-device 同步存储（微信式关档的前置，P2）：按 <b>(userId, 设备槽)</b> 维度的同步队列 + 每设备槽游标。
 * <p>
 * 队列原语复用 {@link OfflineRedisQueue}（LPUSH / 非破坏性最旧优先拉取 / 按 messageId 删除），
 * 与 per-user 的 {@link RedisOfflineMessageService} 同一实现来源。设备槽取 {@link DeviceGroup}
 * （{@code MOBILE/DESKTOP/WEB}，与在线注册表 {@code IMRegisterUser.drivers} 同粒度）。
 * <p>
 * <b>游标（同步水位）</b>：每设备槽记录「该端已 ACK 的最大 messageId」，单调不回退（乱序/重放被忽略）。
 * 用 <b>messageId</b>（雪花，全局按时间单调可比）而非 sequence（后者是<b>会话内</b>序号、跨会话不可比）。
 * 由 per-device ACK 推进（见编排器 {@code acknowledgeForDevice}）。当前用途是<b>可观测水位</b>
 * （对比最新 messageId 即得该端落后程度）；真正的「按会话对账」是 per-(槽,会话) 粒度、属后续独立设计。
 * <p>
 * 默认由 {@link MessageSyncProperties} 门控、上层不启用即完全不写（零变化）。
 */
@Component
@RequiredArgsConstructor
public class DeviceSyncStore {

    private static final String QUEUE_PREFIX = "im:sync:q:";
    private static final String CURSOR_PREFIX = "im:sync:cur:";
    // im-connect 登录时写入的「用户用过的设备槽」持久集合，供精确扇出（避免每条离线消息扇到全部 3 槽）。
    private static final String KNOWN_SLOTS_PREFIX = RedisKeys.Sync.KNOWN_SLOTS_PREFIX;

    /** 单调推进游标：仅当入参 > 现值才覆写并刷新 TTL；否则返回现值。避免乱序/重放把游标拉回。 */
    private static final DefaultRedisScript<Long> ADVANCE_CURSOR_SCRIPT = new DefaultRedisScript<>(
            "local cur = tonumber(redis.call('GET', KEYS[1]) or '0')\n"
                    + "local val = tonumber(ARGV[1])\n"
                    + "if val and val > cur then\n"
                    + "  redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])\n"
                    + "  return val\n"
                    + "end\n"
                    + "return cur",
            Long.class
    );

    // 必须用 StringRedisTemplate（原因见 OfflineRedisQueue：Lua 数值入参不能被 JSON 序列化器加引号）。
    private final StringRedisTemplate redisTemplate;
    private final MessageSyncProperties syncProperties;

    /**
     * 已知设备槽存储档位（旧 SET / 新 Hash 分桶）。默认 SET_ONLY = 零变化。须与 im-connect 侧同名配置一致。非 final=字段注入。
     */
    @Value("${lucky.im.sync.slots.store-mode:SET_ONLY}")
    private SyncSlotsStoreMode slotsStoreMode = SyncSlotsStoreMode.SET_ONLY;

    /** 待批量入队的 per-device 同步项：一个 (收件人, 设备槽, 记录)。 */
    public record DeviceSyncItem(String userId, DeviceGroup group, OfflineMessageRecord record) {
    }

    /** 入队一条到 (userId, group) 的同步队列。 */
    public void store(String userId, DeviceGroup group, OfflineMessageRecord record) {
        if (!StringUtils.hasText(userId) || group == null || record == null) {
            return;
        }
        OfflineRedisQueue.store(redisTemplate, queueKey(userId, group), record, ttl());
    }

    /** 批量入队（扇出由调用方按设备槽决定）。 */
    public void storeBatch(List<DeviceSyncItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        for (DeviceSyncItem item : items) {
            store(item.userId(), item.group(), item.record());
        }
    }

    /** 非破坏性拉取该设备槽至多 max 条（最旧优先）；ACK 前重复拉返回同批。 */
    public List<OfflineMessageRecord> pull(String userId, DeviceGroup group, int max) {
        if (!StringUtils.hasText(userId) || group == null) {
            return List.of();
        }
        return OfflineRedisQueue.pull(redisTemplate, queueKey(userId, group), max);
    }

    /** 客户端确认后按 messageId 从该设备槽删除。 */
    public void acknowledgeDelivered(String userId, DeviceGroup group, String messageId) {
        if (!StringUtils.hasText(userId) || group == null || !StringUtils.hasText(messageId)) {
            return;
        }
        OfflineRedisQueue.ackByMessageId(redisTemplate, queueKey(userId, group), messageId);
    }

    /** 读该设备槽同步水位（已 ACK 的最大 messageId；未同步过为 0）。 */
    public long cursor(String userId, DeviceGroup group) {
        if (!StringUtils.hasText(userId) || group == null) {
            return 0L;
        }
        String value = redisTemplate.opsForValue().get(cursorKey(userId, group));
        return value == null ? 0L : Long.parseLong(value);
    }

    /** 单调推进该设备槽同步水位到 {@code messageId}（雪花），返回推进后的值（入参非更大则返回现值）。 */
    public long advanceCursor(String userId, DeviceGroup group, long messageId) {
        if (!StringUtils.hasText(userId) || group == null || messageId <= 0) {
            return cursor(userId, group);
        }
        Long advanced = redisTemplate.execute(ADVANCE_CURSOR_SCRIPT, List.of(cursorKey(userId, group)),
                String.valueOf(messageId), String.valueOf(syncProperties.getTtlSeconds()));
        return advanced == null ? 0L : advanced;
    }

    /**
     * 读用户「用过的设备槽」（im-connect 登录时写入 {@code im:sync:slots:{userId}}）。
     * 为空/读失败/全非法返回 {@code null} → 调用方应<b>回退全扇出</b>（安全，不漏端）。
     */
    public Set<DeviceGroup> knownSlots(String userId) {
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        Set<String> raw = readKnownSlotNames(userId);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        Set<DeviceGroup> slots = EnumSet.noneOf(DeviceGroup.class);
        for (String name : raw) {
            DeviceGroup group = IMDeviceType.parseGroupOrNull(name);
            if (group != null) {
                slots.add(group);
            }
        }
        return slots.isEmpty() ? null : slots;
    }

    /**
     * 按档位读原始组名集：{@code readsHash} 时先读桶（DUAL miss 回退旧 SET），否则读旧 SET。
     */
    private Set<String> readKnownSlotNames(String userId) {
        if (slotsStoreMode.readsHash()) {
            Set<String> fromHash = readBucketSlotNames(userId);
            if (fromHash != null && !fromHash.isEmpty()) {
                return fromHash;
            }
            if (!slotsStoreMode.fallbackToLegacy()) {
                return fromHash;
            }
        }
        return redisTemplate.opsForSet().members(KNOWN_SLOTS_PREFIX + userId);
    }

    /**
     * 从分桶 Hash 读该 uid 的组名集（field=uid，value=逗号连接的组名）；不存在返回 null。
     */
    private Set<String> readBucketSlotNames(String userId) {
        Object v = redisTemplate.opsForHash().get(RedisKeys.Sync.knownSlotsBucketKey(userId), userId);
        if (v == null) {
            return null;
        }
        String joined = v.toString();
        if (joined.isEmpty()) {
            return null;
        }
        Set<String> out = new HashSet<>();
        for (String tok : joined.split(",")) {
            if (!tok.isEmpty()) {
                out.add(tok);
            }
        }
        return out;
    }

    private Duration ttl() {
        return Duration.ofSeconds(syncProperties.getTtlSeconds());
    }

    private String queueKey(String userId, DeviceGroup group) {
        return QUEUE_PREFIX + userId + ":" + group.name();
    }

    private String cursorKey(String userId, DeviceGroup group) {
        return CURSOR_PREFIX + userId + ":" + group.name();
    }
}
