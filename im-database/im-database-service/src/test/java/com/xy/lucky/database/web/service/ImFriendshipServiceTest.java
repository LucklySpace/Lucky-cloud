package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xy.lucky.database.web.mapper.ImFriendshipMapper;
import com.xy.lucky.domain.po.ImFriendshipPo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 好友软删必须同时 bump update_time：好友列表增量同步靠 update_time 游标，删除也要留下水位。
 */
class ImFriendshipServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(ImFriendshipPo.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void removeOneShouldSoftDeleteAndBumpUpdateTime() {
        ImFriendshipMapper mapper = mock(ImFriendshipMapper.class);
        ImFriendshipService service = new ImFriendshipService(mapper);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.update(isNull(), any())).thenReturn(1);

        assertThat(service.removeOne(1L, 2L)).isTrue();

        ArgumentCaptor<LambdaUpdateWrapper<ImFriendshipPo>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<ImFriendshipPo> wrapper = captor.getValue();
        assertThat(wrapper.getSqlSet()).contains("deleted=", "deleted_time=", "update_time=");
        assertThat(wrapper.getSqlSegment()).contains("user_id =", "friend_id =");
        assertThat(wrapper.getParamNameValuePairs().values()).contains(1L, 2L, true)
                .anySatisfy(v -> assertThat(v).isInstanceOf(LocalDateTime.class));
    }
}
