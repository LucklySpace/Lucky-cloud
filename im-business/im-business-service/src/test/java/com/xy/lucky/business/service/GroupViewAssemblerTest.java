package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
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
    private GroupDomainRepository groupDomainRepository;

    @InjectMocks
    private GroupViewAssembler assembler;

    @Test
    void toGroupDetailVoShouldMapBaseFields() {
        ImGroupPo group = new ImGroupPo().setGroupId(1L).setGroupName("test");
        GroupDetailVo base = new GroupDetailVo().setGroupId(1L).setGroupName("test");
        when(groupMapper.toGroupDetailVo(group)).thenReturn(base);
        when(groupDomainRepository.queryGroupExt(1L)).thenReturn(new ImGroupExtPo()
                .setGroupId(1L)
                .setJoinType((short) 2)
                .setIsMuteAll((short) 1));
        when(groupDomainRepository.queryTopGroupNotice(1L)).thenReturn(new ImGroupNoticePo()
                .setGroupId(1L)
                .setNoticeContent("notice"));

        GroupDetailVo vo = assembler.toGroupDetailVo(group);
        assertEquals(1L, vo.getGroupId());
        assertEquals("test", vo.getGroupName());
        assertEquals(1, vo.getJoinType());
        assertEquals(0, vo.getMuteAll());
        assertEquals("notice", vo.getNotification());
    }
}
