package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.chat.ChatClearDto;
import com.xy.lucky.business.api.dto.chat.ChatCreateDto;
import com.xy.lucky.business.api.dto.chat.ChatListDto;
import com.xy.lucky.business.api.dto.chat.ChatReadDto;
import com.xy.lucky.business.api.dto.chat.ChatUpdateDto;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.domain.mapper.ChatMapper;
import com.xy.lucky.business.exception.ChatException;
import com.xy.lucky.business.repository.chat.ChatSessionRepository;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private ChatMapper chatMapper;
    @Mock
    private ChatSessionRepository chatSessionRepository;
    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;
    @Mock
    private NotificationCenter notificationCenter;
    /** 字段注入的 @DubboReference（不在构造器里），read() 的 211 多端广播依赖它。 */
    @Mock
    private MessageDubboService messageDubboService;

    private ChatServiceImpl chatService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        chatService = new ChatServiceImpl(
                lockExecutor, chatMapper, chatSessionRepository, businessRpcClients, notificationCenter,
                Runnable::run); // 直接执行的 Executor：并行取在测试里同步完成，断言确定性（生产为虚拟线程池）
        // messageDubboService 是 @DubboReference 字段注入（非构造器），只能反射注入
        ReflectionTestUtils.setField(chatService, "messageDubboService", messageDubboService);

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    // ==================== 测试数据工装 ====================

    private static ImSessionPo singleSession(long sessionId, long userA, long userB) {
        return new ImSessionPo().setSessionId(sessionId).setChatType((short) 1)
                .setUserAId(userA).setUserBId(userB);
    }

    private static ImSessionPo groupSession(long sessionId, long groupId) {
        return new ImSessionPo().setSessionId(sessionId).setChatType((short) 2).setGroupId(groupId);
    }

    private static ImUserDataPo userData(long userId, String nickname) {
        return new ImUserDataPo().setUserId(userId).setNickname(nickname);
    }

    private static ImGroupPo groupData(long groupId, String name) {
        return new ImGroupPo().setGroupId(groupId).setGroupName(name);
    }

    @Test
    void createShouldUseTypedSessionAndChatIds() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        ImSessionPo session = new ImSessionPo().setSessionId(100L).setChatType((short) 1).setUserAId(1L).setUserBId(2L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(null);
        when(bizIdService.nextSessionId()).thenReturn(100L);
        when(chatSessionRepository.createSession(any())).thenReturn(true);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);
        when(chatMapper.toNewChatPo(anyLong(), anyLong(), any(ChatCreateDto.class)))
                .thenReturn(new ImChatPo().setOwnerId(1L).setSessionId(100L));
        when(bizIdService.nextChatId()).thenReturn(200L);
        when(chatSessionRepository.createChat(any())).thenReturn(true);
        when(chatSessionRepository.findSession(100L)).thenReturn(session);
        when(chatSessionRepository.findUserData(2L)).thenReturn(new ImUserDataPo().setUserId(2L).setNickname("peer"));

        ChatSessionVo expected = new ChatSessionVo().setChatId(200L).setSessionId(100L);
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any())).thenReturn(expected);

        ChatSessionVo result = chatService.create(request);
        assertNotNull(result);
        assertEquals(200L, result.getChatId());
    }

    /**
     * 会话标题必须按显示口径解析：好友备注 > 昵称。
     * 曾经的 bug：这里直接返回 user.getNickname()，客户端本地 patch 的备注会在下次拉会话列表时被覆盖回昵称
     *（表现为「改了好友备注，私聊页面没生效」）。
     */
    @Test
    void singleSessionTitleShouldPreferMyFriendRemarkOverNickname() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        ImSessionPo session = new ImSessionPo().setSessionId(100L).setChatType((short) 1).setUserAId(1L).setUserBId(2L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(null);
        when(bizIdService.nextSessionId()).thenReturn(100L);
        when(chatSessionRepository.createSession(any())).thenReturn(true);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);
        when(chatMapper.toNewChatPo(anyLong(), anyLong(), any(ChatCreateDto.class)))
                .thenReturn(new ImChatPo().setOwnerId(1L).setSessionId(100L));
        when(bizIdService.nextChatId()).thenReturn(200L);
        when(chatSessionRepository.createChat(any())).thenReturn(true);
        when(chatSessionRepository.findSession(100L)).thenReturn(session);
        when(chatSessionRepository.findUserData(2L)).thenReturn(new ImUserDataPo().setUserId(2L).setNickname("王小二"));
        // 我给他起了备注「老王」
        when(chatSessionRepository.listFriendships(eq(1L), any()))
                .thenReturn(List.of(new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("老王")));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new ChatSessionVo().setChatId(200L).setSessionId(100L));

        chatService.create(request);

        ArgumentCaptor<String> name = ArgumentCaptor.forClass(String.class);
        verify(chatMapper).toSessionVo(any(), any(), anyLong(), any(), name.capture(), any(), any());
        assertEquals("老王", name.getValue());
    }

    /** 没设备注时回退对方昵称（备注为空白同理，空白=未设置）。 */
    @Test
    void singleSessionTitleShouldFallBackToNicknameWithoutRemark() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        ImSessionPo session = new ImSessionPo().setSessionId(100L).setChatType((short) 1).setUserAId(1L).setUserBId(2L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(null);
        when(bizIdService.nextSessionId()).thenReturn(100L);
        when(chatSessionRepository.createSession(any())).thenReturn(true);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);
        when(chatMapper.toNewChatPo(anyLong(), anyLong(), any(ChatCreateDto.class)))
                .thenReturn(new ImChatPo().setOwnerId(1L).setSessionId(100L));
        when(bizIdService.nextChatId()).thenReturn(200L);
        when(chatSessionRepository.createChat(any())).thenReturn(true);
        when(chatSessionRepository.findSession(100L)).thenReturn(session);
        when(chatSessionRepository.findUserData(2L)).thenReturn(new ImUserDataPo().setUserId(2L).setNickname("王小二"));
        when(chatSessionRepository.listFriendships(eq(1L), any()))
                .thenReturn(List.of(new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("   ")));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new ChatSessionVo().setChatId(200L).setSessionId(100L));

        chatService.create(request);

        ArgumentCaptor<String> name = ArgumentCaptor.forClass(String.class);
        verify(chatMapper).toSessionVo(any(), any(), anyLong(), any(), name.capture(), any(), any());
        assertEquals("王小二", name.getValue());
    }

    @Test
    void createShouldRejectSelfSingleChat() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(1L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        assertThrows(ChatException.class, () -> chatService.create(request));
    }

    // ==================== list()：会话列表增量同步读 ====================

    /** 空结果：直接回空 VO，绝不进 buildContext（不发生任何批量装载）。 */
    @Test
    void list_emptyResult_returnsEmptyVoWithoutContextBuild() {
        ChatListDto request = new ChatListDto();
        request.setOwnerId(1L);
        when(chatSessionRepository.listChatsByUserAndSequence(1L, null)).thenReturn(List.of());
        when(chatMapper.toListVo(anyList())).thenAnswer(inv -> new ChatSessionListVo(inv.getArgument(0)));

        ChatSessionListVo vo = chatService.list(request);

        assertThat(vo.getItems()).isEmpty();
        verify(chatSessionRepository, never()).listSessionsByIds(any());
        verify(chatSessionRepository, never()).listUserDataByIds(any());
        verify(chatSessionRepository, never()).listGroupsByIds(any());
        verify(chatSessionRepository, never()).listFriendships(any(), any());
        verify(chatSessionRepository, never()).listMyMemberships(any(), any());
    }

    /** 全量同步（sequence=null）混合单聊+群聊：每个批量装载器只调用一次（绝非逐行回源）。 */
    @Test
    void list_fullSyncMixedChats_batchLoadsEachDependencyExactlyOnce() {
        ChatListDto request = new ChatListDto();
        request.setOwnerId(1L);

        ImChatPo c1 = new ImChatPo().setChatId(201L).setOwnerId(1L).setSessionId(100L);
        ImChatPo c2 = new ImChatPo().setChatId(202L).setOwnerId(1L).setSessionId(101L);
        ImChatPo c3 = new ImChatPo().setChatId(203L).setOwnerId(1L).setSessionId(102L);
        when(chatSessionRepository.listChatsByUserAndSequence(1L, null)).thenReturn(List.of(c1, c2, c3));

        when(chatSessionRepository.listSessionsByIds(any())).thenReturn(List.of(
                singleSession(100L, 1L, 2L), singleSession(101L, 1L, 3L), groupSession(102L, 500L)));
        when(chatSessionRepository.listUserDataByIds(any())).thenReturn(List.of(
                userData(2L, "u2"), userData(3L, "u3")));
        when(chatSessionRepository.listGroupsByIds(any())).thenReturn(List.of(groupData(500L, "g500")));
        when(chatSessionRepository.listFriendships(eq(1L), any())).thenReturn(List.of(
                new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("r2")));
        when(chatSessionRepository.listMyMemberships(eq(1L), any())).thenReturn(List.of(
                new ImGroupMemberPo().setUserId(1L).setGroupId(500L).setRemark("gm")));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    ImChatPo cp = inv.getArgument(0);
                    return new ChatSessionVo().setChatId(cp.getChatId()).setSessionId(cp.getSessionId());
                });
        when(chatMapper.toListVo(anyList())).thenAnswer(inv -> new ChatSessionListVo(inv.getArgument(0)));

        ChatSessionListVo vo = chatService.list(request);

        assertThat(vo.getItems()).hasSize(3);
        verify(chatSessionRepository, times(1)).listSessionsByIds(any());
        verify(chatSessionRepository, times(1)).listUserDataByIds(any());
        verify(chatSessionRepository, times(1)).listGroupsByIds(any());
        verify(chatSessionRepository, times(1)).listFriendships(eq(1L), any());
        verify(chatSessionRepository, times(1)).listMyMemberships(eq(1L), any());
        // 逐行回源的单条路径绝不能被触发
        verify(chatSessionRepository, never()).findSession(anyLong());
        verify(chatSessionRepository, never()).findUserData(anyLong());
        verify(chatSessionRepository, never()).findGroup(anyLong());
    }

    /** 会话列表最后一条消息走 last_message_id 批量取（两类各一次），逐会话单查路径绝不触发。 */
    @Test
    void list_usesBatchLastMessageLookup_noPerSessionQuery() {
        ChatListDto request = new ChatListDto();
        request.setOwnerId(1L);

        // 两个单聊 + 一个群聊，均带 last_message_id（写路径维护）
        ImChatPo c1 = new ImChatPo().setChatId(201L).setOwnerId(1L).setSessionId(100L).setSequence(5L).setLastMessageId(9001L);
        ImChatPo c2 = new ImChatPo().setChatId(202L).setOwnerId(1L).setSessionId(101L).setSequence(7L).setLastMessageId(9002L);
        ImChatPo c3 = new ImChatPo().setChatId(203L).setOwnerId(1L).setSessionId(102L).setSequence(9L).setLastMessageId(9003L);
        when(chatSessionRepository.listChatsByUserAndSequence(1L, null)).thenReturn(List.of(c1, c2, c3));
        when(chatSessionRepository.listSessionsByIds(any())).thenReturn(List.of(
                singleSession(100L, 1L, 2L), singleSession(101L, 1L, 3L), groupSession(102L, 500L)));
        when(chatSessionRepository.listUserDataByIds(any())).thenReturn(List.of(userData(2L, "u2"), userData(3L, "u3")));
        when(chatSessionRepository.listGroupsByIds(any())).thenReturn(List.of(groupData(500L, "g500")));

        when(chatSessionRepository.listPrivateMessagesByIds(any())).thenReturn(List.of(
                new com.xy.lucky.domain.po.ImPrivateMessagePo().setMessageId(9001L).setSessionId(100L),
                new com.xy.lucky.domain.po.ImPrivateMessagePo().setMessageId(9002L).setSessionId(101L)));
        when(chatSessionRepository.listGroupMessagesByIds(any())).thenReturn(List.of(
                new com.xy.lucky.domain.po.ImGroupMessagePo().setMessageId(9003L).setSessionId(102L)));

        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    ImChatPo cp = inv.getArgument(0);
                    return new ChatSessionVo().setChatId(cp.getChatId()).setSessionId(cp.getSessionId());
                });
        when(chatMapper.toListVo(anyList())).thenAnswer(inv -> new ChatSessionListVo(inv.getArgument(0)));

        ChatSessionListVo vo = chatService.list(request);

        assertThat(vo.getItems()).hasSize(3);
        // 批量取：单聊/群聊各恰一次
        verify(chatSessionRepository, times(1)).listPrivateMessagesByIds(argThat(ids -> ids.containsAll(List.of(9001L, 9002L))));
        verify(chatSessionRepository, times(1)).listGroupMessagesByIds(argThat(ids -> ids.contains(9003L)));
        // 逐会话最后一条消息的 N+1 单查路径绝不触发
        verify(chatSessionRepository, never()).listPrivateMessages(anyLong(), anyLong(), anyInt());
        verify(chatSessionRepository, never()).listGroupMessages(anyLong(), anyLong(), anyInt());
    }

    /** 哨兵/非法行（构建出的 VO 缺 chatId/sessionId，如自我会话）被过滤掉。 */
    @Test
    void list_dropsSentinelRowsWithNullIds() {
        ChatListDto request = new ChatListDto();
        request.setOwnerId(1L);

        ImChatPo valid = new ImChatPo().setChatId(201L).setOwnerId(1L).setSessionId(100L);
        ImChatPo selfRow = new ImChatPo().setChatId(202L).setOwnerId(1L).setSessionId(101L);
        when(chatSessionRepository.listChatsByUserAndSequence(1L, null)).thenReturn(List.of(valid, selfRow));

        when(chatSessionRepository.listSessionsByIds(any())).thenReturn(List.of(
                singleSession(100L, 1L, 2L),
                singleSession(101L, 1L, 1L))); // 自我会话 → 哨兵，构建出空 VO
        when(chatSessionRepository.listUserDataByIds(any())).thenReturn(List.of(userData(2L, "u2")));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    ImChatPo cp = inv.getArgument(0);
                    return new ChatSessionVo().setChatId(cp.getChatId()).setSessionId(cp.getSessionId());
                });
        when(chatMapper.toListVo(anyList())).thenAnswer(inv -> new ChatSessionListVo(inv.getArgument(0)));

        ChatSessionListVo vo = chatService.list(request);

        assertThat(vo.getItems()).hasSize(1);
        assertThat(vo.getItems().get(0).getChatId()).isEqualTo(201L);
    }

    // ==================== read()：读游标 + 未读清零 + 211 多端广播 ====================

    /** 无 chat 行（非成员/未建会话）静默返回：不写游标、不改 chat、不广播。 */
    @Test
    void read_nullChat_isSilentNoOp() {
        ChatReadDto request = new ChatReadDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        request.setSequence(20L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);

        chatService.read(request);

        verify(chatSessionRepository, never()).createOrModifyReadCursor(any());
        verify(chatSessionRepository, never()).modifyChat(any());
        verifyNoInteractions(messageDubboService);
    }

    /** 推进游标 + 未读清零 + 广播 211；readSeq 单调取 max(existing, requested)。 */
    @Test
    void read_advancesCursorZeroesUnreadAndBroadcasts211() {
        ChatReadDto request = new ChatReadDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        request.setSequence(20L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(new ImChatPo().setChatId(200L).setReadSeq(3L));

        chatService.read(request);

        ArgumentCaptor<ImSessionReadCursorPo> cursor = ArgumentCaptor.forClass(ImSessionReadCursorPo.class);
        verify(chatSessionRepository).createOrModifyReadCursor(cursor.capture());
        assertThat(cursor.getValue().getReadSeq()).isEqualTo(20L); // 游标写入的是请求值
        assertThat(cursor.getValue().getSessionId()).isEqualTo(100L);

        ArgumentCaptor<ImChatPo> patch = ArgumentCaptor.forClass(ImChatPo.class);
        verify(chatSessionRepository).modifyChat(patch.capture());
        assertThat(patch.getValue().getChatId()).isEqualTo(200L);
        assertThat(patch.getValue().getReadSeq()).isEqualTo(20L);      // max(3,20)
        assertThat(patch.getValue().getUnreadCount()).isEqualTo(0L);

        ArgumentCaptor<Integer> code = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<Object> data = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<String> userId = ArgumentCaptor.forClass(String.class);
        verify(messageDubboService).pushRealtimeToUser(code.capture(), data.capture(), userId.capture());
        assertThat(code.getValue()).isEqualTo(IMessageType.READ_CURSOR_UPDATED.getCode()); // 211
        assertThat(userId.getValue()).isEqualTo("1");
        @SuppressWarnings("unchecked")
        Map<String, Object> notice = (Map<String, Object>) data.getValue();
        assertThat(notice)
                .containsEntry("readSeq", 20L)
                .containsEntry("unread", 0L)
                .containsEntry("sessionId", 100L);
    }

    /** requested < existing：游标写请求值，但 chat 上的 readSeq 保持已有更大值（单调不回退）。 */
    @Test
    void read_readSeqIsMonotonic_keepsExistingWhenRequestedLower() {
        ChatReadDto request = new ChatReadDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        request.setSequence(5L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(new ImChatPo().setChatId(200L).setReadSeq(10L));

        chatService.read(request);

        ArgumentCaptor<ImChatPo> patch = ArgumentCaptor.forClass(ImChatPo.class);
        verify(chatSessionRepository).modifyChat(patch.capture());
        assertThat(patch.getValue().getReadSeq()).isEqualTo(10L); // max(10,5)
    }

    /** 不支持的 chatType → CHAT_MESSAGE_TYPE_UNSUPPORTED。 */
    @Test
    void read_unsupportedChatType_throwsUnsupported() {
        ChatReadDto request = new ChatReadDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(9999);
        ChatException ex = assertThrows(ChatException.class, () -> chatService.read(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED.getCode());
    }

    /** 缺参（ownerId 空）→ PARAM_ERROR。 */
    @Test
    void read_missingParams_throwsParamError() {
        ChatReadDto request = new ChatReadDto();
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        ChatException ex = assertThrows(ChatException.class, () -> chatService.read(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.PARAM_ERROR.getCode());
    }

    /** 广播抛异常不影响已读落库：read() 正常返回，且 chat 仍被更新。 */
    @Test
    void read_broadcastFailure_doesNotFailCall() {
        ChatReadDto request = new ChatReadDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        request.setSequence(20L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(new ImChatPo().setChatId(200L).setReadSeq(3L));
        doThrow(new RuntimeException("broker down"))
                .when(messageDubboService).pushRealtimeToUser(any(), any(), anyString());

        assertThatCode(() -> chatService.read(request)).doesNotThrowAnyException();
        verify(chatSessionRepository).modifyChat(any());
    }

    // ==================== updateSettings() ====================

    /** isMute 与 isTop 均为空 → CHAT_SETTING_REQUIRED（在解析会话前就拦截，无任何仓储交互）。 */
    @Test
    void updateSettings_noFlags_throwsSettingRequired() {
        ChatUpdateDto request = new ChatUpdateDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        ChatException ex = assertThrows(ChatException.class, () -> chatService.updateSettings(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_SETTING_REQUIRED.getCode());
        verify(chatSessionRepository, never()).findChat(anyLong(), anyLong());
    }

    /** 直接提供 sessionId 时按其定位 chat，不走 toId+chatType 的会话解析。 */
    @Test
    void updateSettings_resolvesSessionIdDirectly_skipsToIdLookup() {
        ChatUpdateDto request = new ChatUpdateDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        request.setIsTop(1);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null); // → CHAT_NOT_FOUND

        ChatException ex = assertThrows(ChatException.class, () -> chatService.updateSettings(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_NOT_FOUND.getCode());
        verify(chatSessionRepository).findChat(1L, 100L);
        verify(chatSessionRepository, never()).findSessionBySingleUsers(anyLong(), anyLong());
    }

    /** 无 sessionId 时按 toId+chatType 解析出 sessionId，再据此定位 chat。 */
    @Test
    void updateSettings_resolvesViaToIdAndChatType() {
        ChatUpdateDto request = new ChatUpdateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        request.setIsTop(1);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null); // → CHAT_NOT_FOUND

        ChatException ex = assertThrows(ChatException.class, () -> chatService.updateSettings(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_NOT_FOUND.getCode());
        verify(chatSessionRepository).findSessionBySingleUsers(1L, 2L);
        verify(chatSessionRepository).findChat(1L, 100L);
    }

    /** modifyChat 失败 → CHAT_OPERATION_FAILED，且不广播。 */
    @Test
    void updateSettings_modifyFails_throwsOperationFailed() {
        ChatUpdateDto request = new ChatUpdateDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        request.setIsMute(1);
        when(chatSessionRepository.findChat(1L, 100L))
                .thenReturn(new ImChatPo().setChatId(200L).setSessionId(100L));
        when(chatMapper.toPatchPo(anyLong(), any(ChatUpdateDto.class)))
                .thenReturn(new ImChatPo().setChatId(200L));
        when(chatSessionRepository.modifyChat(any())).thenReturn(false);

        ChatException ex = assertThrows(ChatException.class, () -> chatService.updateSettings(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_OPERATION_FAILED.getCode());
        verify(notificationCenter, never()).notify(anyString(), any());
    }

    /** 成功：CONVERSATION_SETTING_UPDATED 广播携带 {isTop,isMute}。 */
    @Test
    void updateSettings_success_broadcastsSettingUpdatedWithFlags() {
        ChatUpdateDto request = new ChatUpdateDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        request.setIsMute(1);
        request.setIsTop(1);
        when(chatSessionRepository.findChat(1L, 100L))
                .thenReturn(new ImChatPo().setChatId(200L).setSessionId(100L).setOwnerId(1L));
        when(chatMapper.toPatchPo(anyLong(), any(ChatUpdateDto.class)))
                .thenReturn(new ImChatPo().setChatId(200L));
        when(chatSessionRepository.modifyChat(any())).thenReturn(true);
        when(chatSessionRepository.findSession(100L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findUserData(2L)).thenReturn(userData(2L, "peer"));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new ChatSessionVo().setChatId(200L).setSessionId(100L));

        ChatSessionVo vo = chatService.updateSettings(request);

        assertThat(vo.getChatId()).isEqualTo(200L);
        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notificationCenter).notify(eq("1"), event.capture());
        assertThat(event.getValue().type()).isEqualTo(NotificationEventType.CONVERSATION_SETTING_UPDATED);
        assertThat(event.getValue().attributes())
                .containsEntry("isTop", (short) 1)
                .containsEntry("isMute", (short) 1)
                .containsEntry("sessionId", 100L);
    }

    // ==================== clearHistory() ====================

    /** 推进游标至 lastSequence + 未读清零 + CONVERSATION_CLEARED 广播。 */
    @Test
    void clearHistory_advancesCursorZeroesUnreadAndBroadcastsCleared() {
        ChatClearDto request = new ChatClearDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        when(chatSessionRepository.findChat(1L, 100L))
                .thenReturn(new ImChatPo().setChatId(200L).setSessionId(100L).setSequence(42L));
        when(chatSessionRepository.modifyChat(any())).thenReturn(true);

        chatService.clearHistory(request);

        ArgumentCaptor<ImSessionReadCursorPo> cursor = ArgumentCaptor.forClass(ImSessionReadCursorPo.class);
        verify(chatSessionRepository).createOrModifyReadCursor(cursor.capture());
        assertThat(cursor.getValue().getReadSeq()).isEqualTo(42L);
        assertThat(cursor.getValue().getSessionId()).isEqualTo(100L);

        ArgumentCaptor<ImChatPo> patch = ArgumentCaptor.forClass(ImChatPo.class);
        verify(chatSessionRepository).modifyChat(patch.capture());
        assertThat(patch.getValue().getChatId()).isEqualTo(200L);
        assertThat(patch.getValue().getReadSeq()).isEqualTo(42L);
        assertThat(patch.getValue().getUnreadCount()).isEqualTo(0L);

        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notificationCenter).notify(eq("1"), event.capture());
        assertThat(event.getValue().type()).isEqualTo(NotificationEventType.CONVERSATION_CLEARED);
        assertThat(event.getValue().attributes()).containsEntry("sessionId", 100L);
    }

    /** 无 chat → CHAT_NOT_FOUND，不广播。 */
    @Test
    void clearHistory_noChat_throwsChatNotFound() {
        ChatClearDto request = new ChatClearDto();
        request.setOwnerId(1L);
        request.setSessionId(100L);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);

        ChatException ex = assertThrows(ChatException.class, () -> chatService.clearHistory(request));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_NOT_FOUND.getCode());
        verify(notificationCenter, never()).notify(anyString(), any());
    }

    // ==================== one() ====================

    @Test
    void one_found_returnsVo() {
        when(chatSessionRepository.findChat(1L, 100L))
                .thenReturn(new ImChatPo().setChatId(200L).setSessionId(100L).setOwnerId(1L));
        when(chatSessionRepository.findSession(100L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findUserData(2L)).thenReturn(userData(2L, "peer"));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new ChatSessionVo().setChatId(200L).setSessionId(100L));

        ChatSessionVo vo = chatService.one(1L, 100L);
        assertThat(vo.getChatId()).isEqualTo(200L);
    }

    @Test
    void one_notFound_throwsChatNotFound() {
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);
        ChatException ex = assertThrows(ChatException.class, () -> chatService.one(1L, 100L));
        assertThat(ex.getCode()).isEqualTo(ResultCode.CHAT_NOT_FOUND.getCode());
    }

    // ==================== create()：幂等 ====================

    /** 已存在会话/chat 时返回但不重复广播 CONVERSATION_CREATED，也不重复建 session/chat。 */
    @Test
    void create_existingChat_returnsWithoutSecondBroadcast() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findChat(1L, 100L))
                .thenReturn(new ImChatPo().setChatId(200L).setSessionId(100L).setOwnerId(1L));
        when(chatSessionRepository.findSession(100L)).thenReturn(singleSession(100L, 1L, 2L));
        when(chatSessionRepository.findUserData(2L)).thenReturn(userData(2L, "peer"));
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new ChatSessionVo().setChatId(200L).setSessionId(100L));

        ChatSessionVo vo = chatService.create(request);

        assertThat(vo.getChatId()).isEqualTo(200L);
        verify(notificationCenter, never()).notify(anyString(), any());
        verify(chatSessionRepository, never()).createSession(any());
        verify(chatSessionRepository, never()).createChat(any());
    }
}
