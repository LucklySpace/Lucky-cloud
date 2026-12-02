package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xy.lucky.database.web.mapper.ImFriendBlacklistMapper;
import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 拉黑 upsert：同 (user,target) 已有未软删（含 black_until 已过期）旧行时复活/覆盖，而不是插新行撞唯一索引。
 */
class ImFriendBlacklistServiceTest {

    private ImFriendBlacklistMapper mapper;
    private ImFriendBlacklistService service;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(ImFriendBlacklistPo.class);
    }

    @BeforeEach
    void setUp() {
        mapper = mock(ImFriendBlacklistMapper.class);
        service = new ImFriendBlacklistService();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @Test
    void createShouldInsertWhenNoExistingRow() {
        when(mapper.selectOne(any(), anyBoolean())).thenReturn(null);
        when(mapper.insert(any(ImFriendBlacklistPo.class))).thenReturn(1);

        ImFriendBlacklistPo po = new ImFriendBlacklistPo().setId(9L).setUserId(1L).setTargetId(2L).setBlackSource((short) 1);
        assertThat(service.create(po)).isTrue();

        verify(mapper).insert(po);
        verify(mapper, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void createShouldReviveExpiredRowInsteadOfInserting() {
        ImFriendBlacklistPo expired = new ImFriendBlacklistPo().setId(7L).setUserId(1L).setTargetId(2L)
                .setBlackUntil(LocalDateTime.now(ZoneOffset.UTC).minusDays(1));
        when(mapper.selectOne(any(), anyBoolean())).thenReturn(expired);
        when(mapper.update(isNull(), any())).thenReturn(1);

        ImFriendBlacklistPo po = new ImFriendBlacklistPo().setId(9L).setUserId(1L).setTargetId(2L)
                .setBlackReason("again").setBlackSource((short) 1).setBlackUntil(null);
        assertThat(service.create(po)).isTrue();

        verify(mapper, never()).insert(any(ImFriendBlacklistPo.class));
        ArgumentCaptor<LambdaUpdateWrapper<ImFriendBlacklistPo>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<ImFriendBlacklistPo> wrapper = captor.getValue();
        // 按旧行主键更新，black_until 显式置空（转永久），update_time 一并刷新
        assertThat(wrapper.getSqlSegment()).contains("id =");
        assertThat(wrapper.getParamNameValuePairs().values()).contains(7L, "again");
        assertThat(wrapper.getSqlSet()).contains("black_reason=", "black_source=", "black_until=", "update_time=");
    }

    @Test
    void createShouldRejectIncompleteKey() {
        assertThat(service.create(new ImFriendBlacklistPo().setUserId(1L))).isFalse();
        verify(mapper, never()).insert(any(ImFriendBlacklistPo.class));
    }
}
