package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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

    /** 群列表走批量 ext + 置顶公告（各一次），逐群单查绝不触发。 */
    @Test
    void toGroupSummaryVosShouldBatchExtAndNotice_noPerGroupQuery() {
        ImGroupPo g1 = new ImGroupPo().setGroupId(1L).setGroupName("g1");
        ImGroupPo g2 = new ImGroupPo().setGroupId(2L).setGroupName("g2");
        when(groupMapper.toGroupDetailVo(g1)).thenReturn(new GroupDetailVo().setGroupId(1L).setGroupName("g1"));
        when(groupMapper.toGroupDetailVo(g2)).thenReturn(new GroupDetailVo().setGroupId(2L).setGroupName("g2"));
        when(groupMapper.toGroupSummaryVo(any())).thenAnswer(inv -> {
            GroupDetailVo d = inv.getArgument(0);
            return new GroupSummaryVo().setGroupId(d.getGroupId()).setNotification(d.getNotification());
        });
        when(groupDomainRepository.listGroupExtByIds(any())).thenReturn(List.of(
                new ImGroupExtPo().setGroupId(1L).setJoinType((short) 2).setIsMuteAll((short) 0),
                new ImGroupExtPo().setGroupId(2L).setJoinType((short) 1).setIsMuteAll((short) 1)));
        when(groupDomainRepository.listTopGroupNoticesByIds(any())).thenReturn(List.of(
                new ImGroupNoticePo().setGroupId(1L).setNoticeContent("n1")));
        // viewerId=null → 不回填备注（跳过 listMemberRowsOfUser）

        List<GroupSummaryVo> vos = assembler.toGroupSummaryVos(List.of(g1, g2), null);

        assertThat(vos).hasSize(2);
        assertThat(vos.get(0).getNotification()).isEqualTo("n1");
        assertThat(vos.get(1).getNotification()).isNull();
        verify(groupDomainRepository, times(1)).listGroupExtByIds(any());
        verify(groupDomainRepository, times(1)).listTopGroupNoticesByIds(any());
        verify(groupDomainRepository, never()).queryGroupExt(anyLong());
        verify(groupDomainRepository, never()).queryTopGroupNotice(anyLong());
    }
}
