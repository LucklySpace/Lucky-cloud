package com.xy.lucky.business.service;

import com.xy.lucky.core.constants.RedisKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 成员离群/群解散时清理 im:group:policy:{gid}:{uid}，键名走 RedisKeys.GroupPolicy。
 */
class GroupMemberPolicyEvictorTest {

    private StringRedisTemplate redis;
    private SetOperations<String, String> setOps;
    private GroupMemberPolicyEvictor evictor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        setOps = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(setOps);
        evictor = new GroupMemberPolicyEvictor(redis);
    }

    @Test
    void evictMemberShouldDeleteExactKey() {
        evictor.evictMember(10L, 2L);
        verify(redis).delete(RedisKeys.GroupPolicy.PREFIX + "10:2");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evictGroupShouldBatchDeleteMemberKeysAndRemoveFromIndex() {
        evictor.evictGroup(10L, java.util.Arrays.asList(1L, 2L, 2L, null));

        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(redis).delete(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(
                RedisKeys.GroupPolicy.PREFIX + "10:1", RedisKeys.GroupPolicy.PREFIX + "10:2");
        verify(setOps).remove(RedisKeys.GroupPolicy.INDEX, "10");
    }

    @Test
    void evictShouldSwallowRedisFailures() {
        when(redis.delete(anyString())).thenThrow(new IllegalStateException("redis down"));
        assertThatCode(() -> evictor.evictMember(10L, 2L)).doesNotThrowAnyException();
        evictor.evictMember(null, 2L);
        verify(redis, never()).delete((String) null);
    }
}
