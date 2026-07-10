package com.xy.lucky.message.rpc;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.rpc.api.message.BusinessNotificationEvent;
import com.xy.lucky.rpc.api.message.NotificationCategory;
import com.xy.lucky.rpc.api.message.NotificationRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class NotificationDubboServiceImplTest {

    private NotificationRequest request(NotificationCategory category, List<String> recipients, String targetId) {
        return NotificationRequest.of(category, "group.member.left")
                .recipients(recipients)
                .requestId("req-1")
                .entity("group", "100")
                .actor("1")
                .target(targetId)
                .attributes(Map.of("groupId", 100L))
                .build();
    }

    @Test
    void businessNotificationFansOutToEachRecipientWith903() {
        MessageService messageService = mock(MessageService.class);
        NotificationDubboServiceImpl svc = new NotificationDubboServiceImpl(messageService);

        svc.notify(request(NotificationCategory.BUSINESS, List.of("2", "3"), "9"));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        // 逐人投递，信令码=业务通知(903)，persist=false
        verify(messageService).deliverNotification(
                eq(IMessageType.BUSINESS_NOTIFICATION.getCode()), payload.capture(), eq("2"), eq(false));
        verify(messageService).deliverNotification(
                eq(IMessageType.BUSINESS_NOTIFICATION.getCode()), any(), eq("3"), eq(false));
        BusinessNotificationEvent e = (BusinessNotificationEvent) payload.getValue();
        assertThat(e.eventType()).isEqualTo("group.member.left");
        assertThat(e.recipientId()).isEqualTo("2");
        assertThat(e.targetId()).isEqualTo("9");
    }

    @Test
    void systemNotificationUses900() {
        MessageService messageService = mock(MessageService.class);
        NotificationDubboServiceImpl svc = new NotificationDubboServiceImpl(messageService);

        svc.notify(request(NotificationCategory.SYSTEM, List.of("2"), "9"));

        verify(messageService).deliverNotification(
                eq(IMessageType.SYSTEM_NOTIFICATION.getCode()), any(), eq("2"), anyBoolean());
    }

    @Test
    void persistFlagIsPassedThrough() {
        MessageService messageService = mock(MessageService.class);
        NotificationDubboServiceImpl svc = new NotificationDubboServiceImpl(messageService);

        svc.notify(NotificationRequest.of(NotificationCategory.SYSTEM, "system.maintenance")
                .recipients(List.of("2")).persist(true).title("维护").content("凌晨维护").build());

        verify(messageService).deliverNotification(any(), any(), eq("2"), eq(true));
    }

    @Test
    void targetIdDefaultsToRecipientWhenNull() {
        MessageService messageService = mock(MessageService.class);
        NotificationDubboServiceImpl svc = new NotificationDubboServiceImpl(messageService);

        svc.notify(request(NotificationCategory.BUSINESS, List.of("2"), null));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(messageService).deliverNotification(any(), payload.capture(), eq("2"), anyBoolean());
        // targetId 缺省回落为收件人本人
        assertThat(((BusinessNotificationEvent) payload.getValue()).targetId()).isEqualTo("2");
    }

    @Test
    void ignoresEmptyRequest() {
        MessageService messageService = mock(MessageService.class);
        NotificationDubboServiceImpl svc = new NotificationDubboServiceImpl(messageService);

        svc.notify(null);
        svc.notify(request(NotificationCategory.BUSINESS, List.of(), "9"));

        verify(messageService, never()).deliverNotification(any(), any(), any(), anyBoolean());
    }
}
