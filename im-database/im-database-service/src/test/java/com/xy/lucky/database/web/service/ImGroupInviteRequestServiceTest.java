package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xy.lucky.database.web.mapper.ImGroupInviteRequestMapper;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 群解散：一条 UPDATE 把该群全部 pending 申请置为目标状态。
 */
class ImGroupInviteRequestServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(ImGroupInviteRequestPo.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void modifyPendingStatusByGroupShouldIssueSingleConditionalUpdate() {
        ImGroupInviteRequestMapper mapper = mock(ImGroupInviteRequestMapper.class);
        ImGroupInviteRequestService service = new ImGroupInviteRequestService();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.update(isNull(), any())).thenReturn(3);

        assertThat(service.modifyPendingStatusByGroup(10L, (short) 2, 1L)).isEqualTo(3);

        ArgumentCaptor<LambdaUpdateWrapper<ImGroupInviteRequestPo>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<ImGroupInviteRequestPo> wrapper = captor.getValue();
        assertThat(MybatisPlusTestSupport.renderedSql(wrapper)).contains("group_id = 10").contains("invite_status = 0");
        assertThat(wrapper.getSqlSet()).contains("invite_status=", "operator_id=", "handle_time=", "update_time=");
    }

    @Test
    void modifyPendingStatusByGroupShouldNoopOnMissingArgs() {
        ImGroupInviteRequestMapper mapper = mock(ImGroupInviteRequestMapper.class);
        ImGroupInviteRequestService service = new ImGroupInviteRequestService();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThat(service.modifyPendingStatusByGroup(null, (short) 2, 1L)).isZero();
        verify(mapper, never()).update(any(), any());
    }
}
