package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.domain.dto.GroupDto;
import com.xy.lucky.business.domain.mapper.GroupInviteBeanMapper;
import com.xy.lucky.business.domain.mapper.GroupMemberBeanMapper;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupInviteRequestDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import com.xy.lucky.rpc.api.oss.media.MediaDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceMessageContractTest {

    @Mock
    private LeafIdGenerator leafIdGenerator;
    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private MuteService muteService;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private GroupMemberBeanMapper groupMemberBeanMapper;
    @Mock
    private GroupInviteBeanMapper groupInviteBeanMapper;
    @Mock
    private ImUserDataDubboService userDataDubboService;
    @Mock
    private ImGroupDubboService groupDubboService;
    @Mock
    private ImGroupMemberDubboService groupMemberDubboService;
    @Mock
    private ImGroupInviteRequestDubboService groupInviteRequestDubboService;
    @Mock
    private ImGroupExtDubboService groupExtDubboService;
    @Mock
    private ImGroupNoticeDubboService groupNoticeDubboService;
    @Mock
    private MediaDubboService mediaDubboService;
    @Mock
    private MessageDubboService messageDubboService;

    private GroupServiceImpl groupService;

    @BeforeEach
    void setUp() {
        groupService = new GroupServiceImpl(
                leafIdGenerator,
                lockExecutor,
                muteService,
                groupViewAssembler,
                groupMemberBeanMapper,
                groupInviteBeanMapper
        );
        ReflectionTestUtils.setField(groupService, "userDataDubboService", userDataDubboService);
        ReflectionTestUtils.setField(groupService, "groupDubboService", groupDubboService);
        ReflectionTestUtils.setField(groupService, "groupMemberDubboService", groupMemberDubboService);
        ReflectionTestUtils.setField(groupService, "groupInviteRequestDubboService", groupInviteRequestDubboService);
        ReflectionTestUtils.setField(groupService, "groupExtDubboService", groupExtDubboService);
        ReflectionTestUtils.setField(groupService, "groupNoticeDubboService", groupNoticeDubboService);
        ReflectionTestUtils.setField(groupService, "mediaDubboService", mediaDubboService);
        ReflectionTestUtils.setField(groupService, "messageDubboService", messageDubboService);

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    @Test
    void setAnnouncementShouldSendGroupOperationContractMessage() {
        GroupDto dto = new GroupDto()
                .setGroupId(1000L)
                .setUserId(1L)
                .setNotification("公告内容");

        when(groupMemberDubboService.queryOne(1000L, 1L)).thenReturn(new ImGroupMemberPo()
                .setGroupRole((short) 1)
                .setMemberStatus((short) 1));
        when(groupDubboService.queryOne(1000L)).thenReturn(new ImGroupPo()
                .setGroupId(1000L)
                .setGroupName("g1")
                .setNoticeVersion(0L));
        when(groupNoticeDubboService.queryTopOne(1000L)).thenReturn(null);
        when(leafIdGenerator.nextLong(anyString())).thenReturn(8001L);
        when(groupNoticeDubboService.create(any())).thenReturn(true);
        when(groupDubboService.modify(any(ImGroupPo.class))).thenReturn(true);
        when(userDataDubboService.queryOne(1L)).thenReturn(new ImUserDataPo().setUserId(1L).setNickname("owner"));

        groupService.setAnnouncement(dto);

        ArgumentCaptor<IMGroupAction> actionCaptor = ArgumentCaptor.forClass(IMGroupAction.class);
        verify(messageDubboService).sendGroupAction(actionCaptor.capture());
        IMGroupAction action = actionCaptor.getValue();
        assertNotNull(action);
        assertEquals("1000", action.getGroupId());
        assertEquals(IMConstant.SYSTEM, action.getFromId());
        assertEquals(IMessageType.GROUP_MESSAGE.getCode(), action.getMessageType());
        assertEquals(IMessageContentType.GROUP_OPERATION.getCode(), action.getMessageContentType());

        IMessage.GroupOperationMessageBody body = (IMessage.GroupOperationMessageBody) action.getMessageBody();
        assertEquals(IMessageContentType.SET_GROUP_ANNOUNCEMENT.getCode(), body.getOperationType());
        assertEquals("1000", body.getGroupId());
        assertEquals("1", body.getOperatorId());
        assertEquals("群公告已更新：公告内容", body.getDescription());
        assertEquals("公告内容", body.getExtra().get("announcement"));
    }
}
