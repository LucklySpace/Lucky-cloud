package com.xy.lucky.message.service.support;

import com.xy.lucky.domain.po.ImSessionPo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class SingleSessionCacheTest {

    private SingleSessionCache newCache(long ttlMs, int maxSize) {
        SingleSessionCache cache = new SingleSessionCache();
        ReflectionTestUtils.setField(cache, "ttlMs", ttlMs);
        ReflectionTestUtils.setField(cache, "maxSize", maxSize);
        return cache;
    }

    private ImSessionPo session(long id) {
        return new ImSessionPo().setSessionId(id);
    }

    @Test
    void getReturnsCachedSessionRegardlessOfUserOrder() {
        SingleSessionCache cache = newCache(600_000L, 100);
        cache.put(1L, 2L, session(42L));

        assertThat(cache.get(1L, 2L)).extracting(ImSessionPo::getSessionId).isEqualTo(42L);
        // 键与用户对顺序无关
        assertThat(cache.get(2L, 1L)).extracting(ImSessionPo::getSessionId).isEqualTo(42L);
    }

    @Test
    void evictsEldestOneByOneInsteadOfClearingWhenOverCapacity() {
        SingleSessionCache cache = newCache(600_000L, 3);
        cache.put(1L, 100L, session(1L));
        cache.put(2L, 100L, session(2L));
        cache.put(3L, 100L, session(3L));
        // 第 4 条：容量保持为上限，仅淘汰最久未用的 (1,100)，而非整表清空（无雪崩）
        cache.put(4L, 100L, session(4L));

        assertThat(cache.size()).isEqualTo(3);
        assertThat(cache.get(1L, 100L)).isNull();          // 最旧被逐出
        assertThat(cache.get(4L, 100L)).isNotNull();        // 新项在
        assertThat(cache.get(2L, 100L)).isNotNull();        // 其余保留（非 clear）
    }

    @Test
    void recentlyAccessedEntrySurvivesEviction() {
        SingleSessionCache cache = newCache(600_000L, 3);
        cache.put(1L, 100L, session(1L));
        cache.put(2L, 100L, session(2L));
        cache.put(3L, 100L, session(3L));
        // 访问 (1,100) 使其变为最近使用；再插入应逐出次旧的 (2,100)，(1,100) 存活
        assertThat(cache.get(1L, 100L)).isNotNull();
        cache.put(4L, 100L, session(4L));

        assertThat(cache.get(1L, 100L)).isNotNull();
        assertThat(cache.get(2L, 100L)).isNull();
    }

    @Test
    void expiredEntryReturnsNullAndIsEvicted() {
        SingleSessionCache cache = newCache(-1L, 100); // ttl<0 走默认，改用极小 ttl 更直观：
        ReflectionTestUtils.setField(cache, "ttlMs", 1L); // 1ms TTL
        cache.put(1L, 2L, session(7L));
        try {
            Thread.sleep(5L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(cache.get(1L, 2L)).isNull();
        assertThat(cache.size()).isZero();
    }

    @Test
    void maxSizeZeroDisablesCache() {
        SingleSessionCache cache = newCache(600_000L, 0);
        cache.put(1L, 2L, session(9L));
        assertThat(cache.get(1L, 2L)).isNull();
        assertThat(cache.size()).isZero();
    }
}
