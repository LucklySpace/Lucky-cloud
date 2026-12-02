package com.xy.lucky.system.function.email.service;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.rpc.api.push.dto.EmailChannelStatus;
import com.xy.lucky.system.function.email.dto.EmailAdminVo;
import com.xy.lucky.system.function.email.mapper.ImEmailSendLogMapper;
import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.service.ImConfigAdminService;
import com.xy.lucky.system.function.notify.NotificationAdminClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 邮件渠道配置：密码 write-only、基本校验、im-push 状态透传/降级。
 */
class EmailAdminServiceTest {

    private ImConfigAdminService imConfig;
    private NotificationAdminClient client;
    private EmailAdminService service;

    @BeforeEach
    void setUp() {
        imConfig = mock(ImConfigAdminService.class);
        client = mock(NotificationAdminClient.class);
        when(client.emailStatus()).thenReturn(Optional.empty());
        when(imConfig.list()).thenReturn(List.of(new ImConfigVo(1L, "notify.email", "邮件渠道配置",
                "{\"enabled\":true,\"host\":\"smtp.old\",\"port\":587,\"username\":\"u\",\"password\":\"PW-OLD\",\"from\":\"a@x.com\"}",
                "json", "SERVER", true, "", null)));
        service = new EmailAdminService(mock(ImEmailSendLogMapper.class), imConfig, client);
    }

    @Test
    void channelViewMasksPasswordAndReportsStatusAvailability() {
        EmailAdminVo.ChannelView view = service.channel();
        assertThat(view.config().getPassword()).isEqualTo(EmailAdminVo.SECRET_MASK);
        assertThat(view.config().getHost()).isEqualTo("smtp.old");
        assertThat(view.statusAvailable()).isFalse();

        EmailChannelStatus status = new EmailChannelStatus();
        status.setReady(true);
        when(client.emailStatus()).thenReturn(Optional.of(status));
        assertThat(service.channel().status().isReady()).isTrue();
    }

    @Test
    void saveKeepsPasswordWhenBlankOrMasked() {
        EmailAdminVo.ChannelConfig incoming = new EmailAdminVo.ChannelConfig();
        incoming.setEnabled(true);
        incoming.setHost("smtp.new");
        incoming.setPort(465);
        incoming.setSsl(true);
        incoming.setPassword(EmailAdminVo.SECRET_MASK);
        incoming.setFrom("Lucky <noreply@x.com>");

        service.saveChannel(incoming);

        ArgumentCaptor<ImConfigRequest> captor = ArgumentCaptor.forClass(ImConfigRequest.class);
        verify(imConfig).update(captor.capture());
        assertThat(captor.getValue().configKey()).isEqualTo("notify.email");
        assertThat(captor.getValue().configValue()).contains("\"password\":\"PW-OLD\"").contains("\"host\":\"smtp.new\"")
                .contains("\"ssl\":true").doesNotContain(EmailAdminVo.SECRET_MASK);
    }

    @Test
    void saveValidatesPortHostAndFrom() {
        EmailAdminVo.ChannelConfig c = new EmailAdminVo.ChannelConfig();
        c.setPort(70000);
        assertThatThrownBy(() -> service.saveChannel(c)).isInstanceOf(BusinessException.class).hasMessageContaining("端口");
        c.setPort(587);
        c.setEnabled(true);
        c.setHost(" ");
        assertThatThrownBy(() -> service.saveChannel(c)).isInstanceOf(BusinessException.class).hasMessageContaining("SMTP 主机");
        c.setHost("smtp.x");
        c.setFrom("not-an-email");
        assertThatThrownBy(() -> service.saveChannel(c)).isInstanceOf(BusinessException.class).hasMessageContaining("发件人");
    }

    /** eq(condition, col, hash(x)) 的第三个参数先求值——过滤为空时 hash 必须 null 安全（曾致分页 500）。 */
    @Test
    void hashIsNullSafeAndCaseInsensitive() {
        assertThat(EmailAdminService.hash(null)).isNull();
        assertThat(EmailAdminService.hash(" ")).isNull();
        assertThat(EmailAdminService.hash("Carol@Example.com")).isEqualTo(EmailAdminService.hash("carol@example.com"));
    }
}
