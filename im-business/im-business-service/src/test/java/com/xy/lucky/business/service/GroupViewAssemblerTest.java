package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupViewAssemblerTest {

    @Mock
    private GroupMapper groupMapper;
    @Mock
    private ImGroupExtDubboService groupExtDubboService;
    @Mock
    private ImGroupNoticeDubboService groupNoticeDubboService;

    @InjectMocks
    private GroupViewAssembler assembler;

    @Test
    void toGroupDetailVoShouldMapBaseFields() {
        ImGroupPo group = new ImGroupPo().setGroupId(1L).setGroupName("test");
        GroupDetailVo base = new GroupDetailVo().setGroupId(1L).setGroupName("test");
        when(groupMapper.toGroupDetailVo(group)).thenReturn(base);
        when(groupExtDubboService.queryOne(1L)).thenReturn(null);
        when(groupNoticeDubboService.queryTopOne(1L)).thenReturn(null);

        GroupDetailVo vo = assembler.toGroupDetailVo(group);
        assertEquals(1L, vo.getGroupId());
        assertEquals("test", vo.getGroupName());
    }
}
