package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.enums.RouteWriteMode;
import com.xy.lucky.core.model.IMRouteValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 在线注册表的读取与<b>比较并写入</b>（CAS）——同时承载灰度期的「旧 String 键 {@code im:user:{uid}}」与
 * 「新 Hash 分桶 {@code im:route:{bucket}}（field=uid）」两套存储，由 {@link RouteWriteMode}/{@link RouteReadMode} 切换。
 *
 * <p><b>为什么用 CAS 取代分布式锁</b>：注册表更新是「读 → 改 drivers → 写」的 read-modify-write，
 * 需防并发登录/断连互相覆盖（lost update）。CAS 把「校验旧值 + 保留 TTL 写回」压进<b>一个 Lua 脚本</b>，
 * Redis 单线程执行天然原子，总往返降到「读 + EVAL 共 2 次」，无自旋、无锁 TTL 误放窗口。
 * 冲突（并发写入，通常是同用户顶替登录）由调用方重读重算再试，语义与加锁等价。
 *
 * <p><b>灰度双写（primary/mirror）</b>：CAS 只作用在<b>被读方读取</b>的那个库（primary，防 lost update）；
 * 另一库（mirror）在 primary 成功后 best-effort 镜像同一份字节，供下一步平滑切读/内存实测预热。
 * primary 由 write-mode 决定（{@link RouteWriteMode#primaryIsHash()}）。
 *
 * <p><b>字段级 TTL</b>：Hash 侧用 Redis 7.4 的 {@code HPEXPIRE}/{@code HPTTL} 做 per-field 过期，
 * 语义对齐 String 侧的 {@code PX}/{@code PTTL}——CAS 写回时读取剩余字段 TTL 原样保留，取不到则回落默认值，
 * 杜绝把注册表写成永不过期的僵尸字段。依赖 <b>Redis ≥ 7.4</b>。
 */
@Slf4j(topic = LogConstant.Redis)
@Component
public class UserRouteStore {

    /**
     * 约定：newValue 传空串表示删除。
     */
    public static final String DELETE = "";

    /**
     * {@link #upsertDrivers} 的 CAS 冲突重试上限；同用户并发登录极少，超限即兜底强写。
     */
    private static final int UPSERT_CAS_MAX_ATTEMPTS = 5;

    /**
     * String 键 CAS：返回 1 已应用；0 旧值不匹配（并发写入）需重试。保留原 TTL（PTTL 取不到回落默认）。
     */
    private static final DefaultRedisScript<Long> STRING_CAS = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current == false then
              if ARGV[2] == '' then return 1 end
              return 0
            end
            if current ~= ARGV[1] then return 0 end
            if ARGV[2] == '' then redis.call('DEL', KEYS[1]); return 1 end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl == nil or ttl <= 0 then ttl = tonumber(ARGV[3]) end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ttl)
            return 1
            """, Long.class);

    /**
     * Hash 字段「不存在才创建」+ 设 field TTL。返回 1 已创建；0 字段已存在（调用方改走 CAS）。
     */
    private static final DefaultRedisScript<Long> HASH_CREATE = new DefaultRedisScript<>("""
            if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 1 then return 0 end
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            redis.call('HPEXPIRE', KEYS[1], tonumber(ARGV[3]), 'FIELDS', 1, ARGV[1])
            return 1
            """, Long.class);

    /**
     * Hash 字段无条件写入 + 设 field TTL（forceSet / mirror 用）。恒返回 1。
     */
    private static final DefaultRedisScript<Long> HASH_SET = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            redis.call('HPEXPIRE', KEYS[1], tonumber(ARGV[3]), 'FIELDS', 1, ARGV[1])
            return 1
            """, Long.class);

    /**
     * Hash 字段 CAS（对齐 STRING_CAS 语义 + field TTL 保留）。
     * KEYS[1]=bucketKey；ARGV[1]=field；ARGV[2]=expected；ARGV[3]=newVal（''删）；ARGV[4]=defaultTtlMs。
     * 注：7.4 的 HSET 会清掉字段既有 TTL（无 KEEPTTL），故先 HPTTL 读残余、HSET、再 HPEXPIRE 重设。
     */
    private static final DefaultRedisScript<Long> HASH_CAS = new DefaultRedisScript<>("""
            local cur = redis.call('HGET', KEYS[1], ARGV[1])
            if cur == false then
              if ARGV[3] == '' then return 1 end
              return 0
            end
            if cur ~= ARGV[2] then return 0 end
            if ARGV[3] == '' then redis.call('HDEL', KEYS[1], ARGV[1]); return 1 end
            local t = redis.call('HPTTL', KEYS[1], 'FIELDS', 1, ARGV[1])
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[3])
            local pttl = t[1]
            if pttl and pttl > 0 then
              redis.call('HPEXPIRE', KEYS[1], pttl, 'FIELDS', 1, ARGV[1])
            else
              redis.call('HPEXPIRE', KEYS[1], tonumber(ARGV[4]), 'FIELDS', 1, ARGV[1])
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashOps;

    @Value("${lucky.im.route.write-mode:STRING_ONLY}")
    private RouteWriteMode writeMode = RouteWriteMode.STRING_ONLY;

    @Value("${lucky.im.route.read-mode:STRING_ONLY}")
    private RouteReadMode readMode = RouteReadMode.STRING_ONLY;

    public UserRouteStore(StringRedisTemplate redis) {
        this.redis = redis;
        this.hashOps = redis.opsForHash();
    }

    // ==================== 写方 API（primary 由 write-mode 决定） ====================

    /**
     * 写方 read-modify-write 的读基准快照。
     *
     * @param value      合并基准（primary 值；{@code DUAL_HASH_PRIMARY} 下 Hash miss 时为 String 镜像值）；两处都无则 null
     * @param primaryHit primary 是否命中——命中走 CAS；未命中时 {@code value} 只是合并基准，写入须走 createIfAbsent
     */
    public record Snapshot(String value, boolean primaryHit) {
        static final Snapshot EMPTY = new Snapshot(null, false);
    }

    /**
     * 读 CAS-primary 的当前原始值（供写方做 read-modify-write 的比较基准）；不存在返回 null。
     * <p>{@code DUAL_HASH_PRIMARY} 下 Hash miss 回退读 String 镜像：切主前登录的存量路由只在 String 里，
     * 若按「无记录」新建会把他端 driver 整份丢掉。回退值仅是合并基准，见 {@link #readSnapshot}。
     */
    public String readForUpdate(String userId) {
        return readSnapshot(userId).value();
    }

    /**
     * 同 {@link #readForUpdate}，但区分「primary 命中」与「回退镜像/无记录」，供 {@link #upsertDrivers} 选写法。
     */
    public Snapshot readSnapshot(String userId) {
        String primary = writeMode.primaryIsHash() ? hashGet(userId) : stringGet(userId);
        if (primary != null) {
            return new Snapshot(primary, true);
        }
        if (writeMode.primaryIsHash() && writeMode.mirrorEnabled()) {
            String mirrored = stringGet(userId);
            return mirrored == null ? Snapshot.EMPTY : new Snapshot(mirrored, false);
        }
        return Snapshot.EMPTY;
    }

    /**
     * 把本节点的一组 driver 合并写入该用户路由值：读基准 → 合并 → 创建/CAS，冲突重读重算，超限兜底强写。
     * 登录（本端单 driver）与心跳回填（本节点该用户全部 driver）共用此入口。
     *
     * <p>CAS 取代 per-user 分布式锁串行化「读→改 drivers→写」：语义等价（防多端并发登录/清理互相覆盖
     * 丢 driver 的 lost update），但把每次登录的 Redis 往返从「抢锁+GET+PTTL+SET+放锁 共 5 次」降到
     * 「读 + 创建/CAS 共 2 次」，且无自旋抢锁、无锁 TTL 误放窗口——十万级连接风暴下不再把队列打满。
     *
     * <p>基准值存在但<b>两种线格式都解析不了</b>时不能静默当「无记录」：记 WARN（{@code status=unparsable}）后
     * 按新建覆盖——无法合并只能覆盖，但写入仍以原始串做 CAS 基准，不会踩掉期间的并发写入。
     *
     * @param drivers key=设备分组名（MOBILE/DESKTOP/WEB），value=本节点该端 driver
     */
    public void upsertDrivers(String userId, String brokerId, Map<String, IMRouteValue.Driver> drivers, long ttlMillis) {
        for (int attempt = 1; attempt <= UPSERT_CAS_MAX_ATTEMPTS; attempt++) {
            Snapshot snapshot = readSnapshot(userId);
            String newValue = JacksonUtil.toJSONString(merge(userId, snapshot.value(), brokerId, drivers));
            boolean applied = snapshot.primaryHit()
                    ? compareAndSet(userId, snapshot.value(), newValue, ttlMillis)  // 增量端/重登：旧值须未变
                    : createIfAbsent(userId, newValue, ttlMillis);                  // primary 无记录（含回退镜像基准）
            if (applied) {
                return;
            }
            // 冲突：期间有并发写入（同用户另一端登录/清理刚改过）→ 重读重算再试
        }
        // 极端争用兜底：CAS 多次未果时无条件强写（last-writer），由后续心跳续期/清理收敛。
        log.warn("路由 CAS 多次冲突，兜底强写: event=connect.route action=upsert status=fallback userId={} groups={}",
                userId, drivers.keySet());
        forceSet(userId, JacksonUtil.toJSONString(merge(userId, readForUpdate(userId), brokerId, drivers)), ttlMillis);
    }

    /**
     * 读取现有路由值（或新建）并写入本节点 driver。
     * <p>路由值用 slim 的 {@link IMRouteValue}：userId=键本身不再重复存、token 永不落表、deviceId 无路由用途已去除。
     * brokerId 记在 driver 上（用户级 brokerId 是单值，后登录端会覆盖先登录端，跨节点多端只留最后一个 →
     * 其余端收不到实时消息）；下行路由取 {@code allBrokerIds()} 的并集。
     */
    private static IMRouteValue merge(String userId, String current, String brokerId,
                                      Map<String, IMRouteValue.Driver> drivers) {
        IMRouteValue routeValue = RouteValueCodec.decode(current).orElseGet(() -> {
            if (current != null) {
                log.warn("路由值无法解析，按新建覆盖: event=connect.route action=merge status=unparsable userId={} payloadSize={}",
                        userId, current.length());
            }
            return new IMRouteValue().setDrivers(new HashMap<>());
        });
        routeValue.setBrokerId(brokerId).getDrivers().putAll(drivers);
        return routeValue;
    }

    /**
     * 仅当 primary 无该记录时创建；成功后镜像到另一库。返回 false 表示已被并发创建，调用方改走 {@link #compareAndSet}。
     */
    public boolean createIfAbsent(String userId, String value, long ttlMillis) {
        long ttl = Math.max(1L, ttlMillis);
        boolean created = writeMode.primaryIsHash()
                ? runHash(HASH_CREATE, userId, value, Long.toString(ttl))
                : Boolean.TRUE.equals(redis.opsForValue()
                .setIfAbsent(RouteKeys.legacyStringKey(userId), value, Duration.ofMillis(ttl)));
        if (created) {
            mirror(userId, value, ttl);
        }
        return created;
    }

    /**
     * 仅当 primary 当前值仍等于 {@code expected} 时写入 {@code newValue}（{@link #DELETE} 表示删除），保留原 TTL；
     * 成功后镜像到另一库。
     *
     * @return true 已应用；false 期间有并发写入，调用方应重读重算后再试
     */
    public boolean compareAndSet(String userId, String expected, String newValue, long defaultTtlMillis) {
        long ttl = Math.max(1L, defaultTtlMillis);
        boolean applied = writeMode.primaryIsHash()
                ? runHash(HASH_CAS, userId, expected, newValue, Long.toString(ttl))
                : run(STRING_CAS, RouteKeys.legacyStringKey(userId), expected, newValue, Long.toString(ttl));
        if (applied) {
            mirror(userId, newValue, ttl);
        }
        return applied;
    }

    /**
     * 极端争用兜底：无条件写入（last-writer）到当前 write-mode 需要写的所有库。
     */
    public void forceSet(String userId, String value, long ttlMillis) {
        long ttl = Math.max(1L, ttlMillis);
        if (writeMode.writesString()) {
            redis.opsForValue().set(RouteKeys.legacyStringKey(userId), value, Duration.ofMillis(ttl));
        }
        if (writeMode.writesHash()) {
            runHash(HASH_SET, userId, value, Long.toString(ttl));
        }
    }

    // ==================== 读方 API（由 read-mode 决定，供连接层读取者如 DeviceChangeNotifier） ====================

    /**
     * 读注册表原始 JSON：{@code HASH_FIRST} 先读 Hash、miss 回退 String；{@code STRING_ONLY} 只读 String；不存在返回 null。
     */
    public String readRoute(String userId) {
        if (readMode.readsHash()) {
            String v = hashGet(userId);
            if (v != null) {
                return v;
            }
            return readMode.fallbackToString() ? stringGet(userId) : null;
        }
        return stringGet(userId);
    }

    // ==================== 内部 ====================

    /**
     * 镜像同一份字节到<b>非 primary</b> 的那个库（best-effort，失败只告警——由后续写入/心跳自愈）。
     */
    private void mirror(String userId, String valueOrDelete, long ttlMillis) {
        if (!writeMode.mirrorEnabled()) {
            return;
        }
        boolean mirrorIsHash = !writeMode.primaryIsHash();
        try {
            if (DELETE.equals(valueOrDelete)) {
                if (mirrorIsHash) {
                    hashOps.delete(RouteKeys.bucketKey(userId), userId);
                } else {
                    redis.delete(RouteKeys.legacyStringKey(userId));
                }
            } else if (mirrorIsHash) {
                runHash(HASH_SET, userId, valueOrDelete, Long.toString(ttlMillis));
            } else {
                redis.opsForValue().set(RouteKeys.legacyStringKey(userId), valueOrDelete, Duration.ofMillis(ttlMillis));
            }
        } catch (RuntimeException e) {
            log.warn("路由镜像写入失败，交由后续写入/心跳自愈: event=connect.route action=mirror status=degraded userId={} mirror={} reason={}",
                    userId, mirrorIsHash ? "hash" : "string", e.getMessage());
        }
    }

    private String stringGet(String userId) {
        return redis.opsForValue().get(RouteKeys.legacyStringKey(userId));
    }

    private String hashGet(String userId) {
        return hashOps.get(RouteKeys.bucketKey(userId), userId);
    }

    /**
     * 执行 Hash 脚本：KEYS[1]=bucketKey，ARGV[1]=field(uid) 恒定，其余按脚本追加。
     */
    private boolean runHash(DefaultRedisScript<Long> script, String userId, String... tailArgs) {
        String[] args = new String[tailArgs.length + 1];
        args[0] = userId; // field
        System.arraycopy(tailArgs, 0, args, 1, tailArgs.length);
        Long r = redis.execute(script, Collections.singletonList(RouteKeys.bucketKey(userId)), (Object[]) args);
        return r != null && r == 1L;
    }

    private boolean run(DefaultRedisScript<Long> script, String key, String... args) {
        Long r = redis.execute(script, Collections.singletonList(key), (Object[]) args);
        return r != null && r == 1L;
    }
}
