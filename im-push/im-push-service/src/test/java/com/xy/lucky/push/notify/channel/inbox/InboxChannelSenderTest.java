package com.xy.lucky.push.notify.channel.inbox;

import com.xy.lucky.domain.po.ImSystemNoticePo;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeDubboService;
import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeUserDubboService;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InboxChannelSenderTest {

    private final ImSystemNoticeDubboService noticeService = mock(ImSystemNoticeDubboService.class);
    private final ImSystemNoticeUserDubboService noticeUserService = mock(ImSystemNoticeUserDubboService.class);
    private final NotifyRpcClients clients = mock(NotifyRpcClients.class);
    private final InboxChannelSender sender = new InboxChannelSender(clients);

    private RenderedMessage message() {
        return new RenderedMessage("公告", "系统维护通知", "TEXT", "SYSTEM", Map.of());
    }

    InboxChannelSenderTest() {
        when(clients.getSystemNoticeService()).thenReturn(noticeService);
        when(clients.getSystemNoticeUserService()).thenReturn(noticeUserService);
    }

    @Test
    void channelIsInboxAndAlwaysEnabled() {
        assertThat(sender.channel()).isEqualTo(NotificationChannel.INBOX);
        assertThat(sender.enabled()).isTrue();
    }

    @Test
    void persistsNoticeAndUserLinkWithSharedSnowflakeId() {
        when(noticeService.create(any())).thenReturn(true);
        when(noticeUserService.create(any())).thenReturn(true);

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("42", "42"), message());

        assertThat(result.accepted()).isTrue();
        ArgumentCaptor<ImSystemNoticePo> noticeCaptor = ArgumentCaptor.forClass(ImSystemNoticePo.class);
        verify(noticeService).create(noticeCaptor.capture());
        ImSystemNoticePo notice = noticeCaptor.getValue();
        assertThat(notice.getNoticeId()).isNotNull();
        assertThat(notice.getTitle()).isEqualTo("公告");
        assertThat(notice.getContent()).isEqualTo("系统维护通知");

        ArgumentCaptor<ImSystemNoticeUserPo> userCaptor = ArgumentCaptor.forClass(ImSystemNoticeUserPo.class);
        verify(noticeUserService).create(userCaptor.capture());
        assertThat(userCaptor.getValue().getUserId()).isEqualTo(42L);
        assertThat(userCaptor.getValue().getNoticeId()).isEqualTo(notice.getNoticeId());
    }

    @Test
    void failsWhenNoticeNotPersistedAndSkipsUserLink() {
        when(noticeService.create(any())).thenReturn(false);

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("42", "42"), message());

        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).isEqualTo("notice not persisted");
        verify(noticeUserService, never()).create(any());
    }

    @Test
    void skipsNonNumericUserId() {
        ChannelDeliveryResult result = sender.send(NotificationTarget.of("abc", "abc"), message());
        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).isEqualTo("non-numeric userId");
        verify(noticeService, never()).create(any());
    }
}
