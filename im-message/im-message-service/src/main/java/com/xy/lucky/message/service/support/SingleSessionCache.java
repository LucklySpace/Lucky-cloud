package com.xy.lucky.message.service.support;

import com.xy.lucky.domain.po.ImSessionPo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单聊会话本地缓存：以「双方用户 ID（有序对）」为键缓存 {@link ImSessionPo}，
 * 让热会话发消息时省掉「查会话」的 DB 往返。
 *
 * <p><b>为什么是有界 LRU 而非满了 clear()</b>：旧实现满容量时整表 {@code clear()}，高并发下会周期性
 * 缓存雪崩——瞬间所有单聊都回落 DB 查会话，把 DB 打出尖刺。这里用 accessOrder 的 {@link LinkedHashMap}
 * + {@code removeEldestEntry} 逐个淘汰最久未用项，容量平滑、无雪崩。TTL 到期在读取时惰性剔除。</p>
 *
 * <p>并发：{@link Collections#synchronizedMap} 全表锁保护。缓存操作只是一次 get/put（纳秒级临界区），
 * 相对它替代的 DB 往返可忽略；且远优于 clear() 雪崩后的 DB 尖刺。</p>
 */
@Component
public class SingleSessionCache {

    private static final long DEFAULT_TTL_MS = Duration.ofMinutes(10).toMillis();
    private static final int DEFAULT_MAX_SIZE = 100_000;

    @Value("${lucky.im.message.session-cache.single-ttl-ms:600000}")
    private long ttlMs;

    /** 最大容量：>0 生效；=0 关闭缓存；<0 用默认。 */
    @Value("${lucky.im.message.session-cache.single-max-size:100000}")
    private int maxSize;

    private final Map<Key, Entry> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Key, Entry> eldest) {
                    return size() > effectiveMaxSize();
                }
            });

    /** 命中且未过期返回会话，否则 null（过期项惰性剔除）。 */
    public ImSessionPo get(long userAId, long userBId) {
        if (effectiveMaxSize() == 0) {
            return null;
        }
        Key key = Key.of(userAId, userBId);
        Entry entry = cache.get(key);
        if (entry == null) {
            return null;
        }
        if (System.currentTimeMillis() - entry.cachedAtMs() > effectiveTtlMs()) {
            cache.remove(key);
            return null;
        }
        return entry.session();
    }

    public void put(long userAId, long userBId, ImSessionPo session) {
        if (session == null || effectiveMaxSize() == 0) {
            return;
        }
        cache.put(Key.of(userAId, userBId), new Entry(session, System.currentTimeMillis()));
    }

    /** 当前缓存条数（监控/测试用）。 */
    public int size() {
        return cache.size();
    }

    private int effectiveMaxSize() {
        if (maxSize == 0) {
            return 0;
        }
        return maxSize > 0 ? maxSize : DEFAULT_MAX_SIZE;
    }

    private long effectiveTtlMs() {
        return ttlMs > 0 ? ttlMs : DEFAULT_TTL_MS;
    }

    /** 单聊会话与用户对无关顺序，键统一为 (min, max)。 */
    private record Key(long userAId, long userBId) {
        static Key of(long a, long b) {
            return a <= b ? new Key(a, b) : new Key(b, a);
        }
    }

    private record Entry(ImSessionPo session, long cachedAtMs) {
    }
}
