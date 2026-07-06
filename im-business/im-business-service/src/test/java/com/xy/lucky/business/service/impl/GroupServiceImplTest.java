package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.group.GroupCreateDto;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GroupServiceImplTest {

    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;
    @Mock
    private GroupDomainRepository groupDomainRepository;
    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private MuteService muteService;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private GroupMapper groupMapper;

    private GroupServiceImpl groupService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        groupService = new GroupServiceImpl(
                groupDomainRepository,
                businessRpcClients,
                lockExecutor,
                muteService,
                groupViewAssembler,
                groupMapper
        );
        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    @Test
    void createGroupShouldUseTypedBizIds() {
        GroupCreateDto request = new GroupCreateDto();
        request.setUserId(1L);
        request.setMemberIds(List.of(1L, 2L, 2L, 3L));

        when(bizIdService.nextGroupId()).thenReturn(1000L);
        when(groupDomainRepository.createGroup(any())).thenReturn(true);
        when(groupDomainRepository.createGroupExt(any())).thenReturn(true);
        when(bizIdService.nextGroupMemberId()).thenReturn(2000L, 2001L, 2002L);
        when(bizIdService.nextGroupMemberSortId()).thenReturn(1L, 2L, 3L);
        when(groupDomainRepository.createGroupMembersBatch(any())).thenReturn(true);
        when(groupDomainRepository.countGroupMembers(1000L)).thenReturn(3L);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupMapper.toTextResult("1000")).thenReturn(new GroupTextResultVo("1000"));

        GroupTextResultVo result = groupService.createGroup(request);
        assertEquals("1000", result.getValue());
        verify(bizIdService, times(1)).nextGroupId();
        verify(groupDomainRepository).createGroupMembersBatch(argThat(members -> {
            List<ImGroupMemberPo> list = (List<ImGroupMemberPo>) members;
            return list.size() == 3
                    && list.stream().map(ImGroupMemberPo::getUserId).toList().equals(List.of(1L, 2L, 3L));
        }));
    }
}
