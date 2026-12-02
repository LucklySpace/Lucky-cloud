package com.xy.lucky.push.notify.channel.push;

import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PushChannelSenderTest {

    private final PushTaskService taskService = mock(PushTaskService.class);
    private final PushProperties properties = new PushProperties();
    private final PushChannelSender sender = new PushChannelSender(taskService, properties);

    private RenderedMessage message() {
        return new RenderedMessage("标题", "正文", "TEXT", "SECURITY", Map.of());
    }

    @Test
    void channelIsPushAndEnablementFollowsPushProperties() {
        assertThat(sender.channel()).isEqualTo(NotificationChannel.PUSH);
        assertThat(sender.enabled()).isFalse();
        properties.setEnabled(true);
        assertThat(sender.enabled()).isTrue();
    }

    @Test
    void enqueuesViaTaskServiceWithParsedCategoryAndReportsAccepted() {
        when(taskService.enqueueDirect(eq("u1"), eq("标题"), eq("正文"), eq(PushCategory.SECURITY)))
                .thenReturn(PushSendResult.accepted("task-1"));

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("u1", "u1"), message());

        assertThat(result.accepted()).isTrue();
        assertThat(result.reason()).isEqualTo("task-1");
    }

    @Test
    void mapsSkippedTaskResultToSkipped() {
        when(taskService.enqueueDirect(eq("u1"), eq("标题"), eq("正文"), eq(PushCategory.SECURITY)))
                .thenReturn(PushSendResult.skipped("push disabled"));

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("u1", "u1"), message());

        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).isEqualTo("push disabled");
    }
}
