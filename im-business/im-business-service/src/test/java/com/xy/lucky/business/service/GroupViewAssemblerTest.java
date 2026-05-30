package com.xy.lucky.business.service;

import com.xy.lucky.business.domain.mapper.GroupBeanMapper;
import com.xy.lucky.business.domain.vo.GroupVo;
import com.xy.lucky.core.enums.IMStatus;
import com.xy.lucky.core.enums.ImGroupJoinStatus;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GroupViewAssemblerTest {

    @Test
    void toGroupVoShouldAggregateGroupExtAndTopNotice() {
        GroupBeanMapper groupBeanMapper = mock(GroupBeanMapper.class);
        ImGroupExtDubboService groupExtDubboService = mock(ImGroupExtDubboService.class);
        ImGroupNoticeDubboService groupNoticeDubboService = mock(ImGroupNoticeDubboService.class);

        GroupViewAssembler assembler = new GroupViewAssembler(groupBeanMapper);
        ReflectionTestUtils.setField(assembler, "groupExtDubboService", groupExtDubboService);
        ReflectionTestUtils.setField(assembler, "groupNoticeDubboService", groupNoticeDubboService);

        ImGroupPo group = new ImGroupPo();
        group.setGroupId(1001L);

        GroupVo baseVo = new GroupVo();
        baseVo.setGroupId(1001L);
        when(groupBeanMapper.toGroupVo(group)).thenReturn(baseVo);

        ImGroupExtPo groupExt = new ImGroupExtPo();
        groupExt.setJoinType((short) 2);
        groupExt.setMuteAll((short) 1);
        when(groupExtDubboService.queryOne(1001L)).thenReturn(groupExt);

        ImGroupNoticePo topNotice = new ImGroupNoticePo();
        topNotice.setGroupNotice("置顶公告");
        when(groupNoticeDubboService.queryTopOne(1001L)).thenReturn(topNotice);

        GroupVo result = assembler.toGroupVo(group);

        assertEquals(ImGroupJoinStatus.APPROVE.getCode(), result.getApplyJoinType());
        assertEquals(IMStatus.NO.getCode(), result.getMute());
        assertEquals("置顶公告", result.getNotification());
    }
}
