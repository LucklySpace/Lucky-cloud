package com.xy.lucky.push.notify;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.xy.lucky.push.domain.PushTemplatePo;
import com.xy.lucky.push.mapper.PushTemplateMapper;
import com.xy.lucky.push.notify.render.NotificationTemplateRenderer;
import com.xy.lucky.rpc.api.push.dto.NotificationRecipient;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 编排层核心不变量：幂等命中、渠道解析、缺地址跳过、模板多语言兜底。
 * 投递线程池注入同步执行（{@code Runnable::run}），让「受理 → 投递」整条链在测试内可断言。
 */
class NotificationServiceTest {

    private PushTemplateMapper templateMapper;
    private RedisTemplate<String, Object> redisTemplate;
    private ValueOperations<String, Object> valueOps;
    private NotificationChannelSender emailSender;
    private final Executor sync = Runnable::run;

    /** LambdaQueryWrapper 依赖实体 TableInfo 缓存，纯单测无 Spring 容器须手动注册。 */
    @BeforeAll
    static void initMybatisPlusLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, PushTemplatePo.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        templateMapper = mock(PushTemplateMapper.class);
        redisTemplate = mock(RedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        emailSender = mock(NotificationChannelSender.class);
        when(emailSender.channel()).thenReturn(NotificationChannel.EMAIL);
        when(emailSender.enabled()).thenReturn(true);
        when(emailSender.send(any(), any())).thenReturn(ChannelDeliveryResult.success());
    }

    private NotificationService service(NotificationChannelSender... senders) {
        return new NotificationService(templateMapper, new NotificationTemplateRenderer(),
                redisTemplate, sync, List.of(senders));
    }

    private PushTemplatePo template(String channel, String locale, String title, String body) {
        PushTemplatePo po = new PushTemplatePo();
        po.setTemplateCode("verify.code");
        po.setChannel(channel);
        po.setLocale(locale);
        po.setTitleTemplate(title);
        po.setBodyTemplate(body);
        po.setContentType("TEXT");
        po.setCategory("SECURITY");
        return po;
    }

    private NotificationSendCommand command(List<NotificationChannel> channels, NotificationRecipient... recipients) {
        NotificationSendCommand cmd = new NotificationSendCommand();
        cmd.setTemplateCode("verify.code");
        cmd.setChannels(channels);
        cmd.setRecipients(List.of(recipients));
        cmd.setVariables(Map.of("code", "1234"));
        return cmd;
    }

    @Test
    void idempotencyHitReturnsDuplicatedWithoutSending() {
        when(valueOps.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(false);
        NotificationService service = service(emailSender);

        NotificationSendCommand cmd = command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com"));
        cmd.setIdempotencyKey("k-1");

        NotificationSendResult result = service.send(cmd);

        assertThat(result.isDuplicated()).isTrue();
        assertThat(result.isAccepted()).isFalse();
        verify(emailSender, never()).send(any(), any());
    }

    @Test
    void rendersTemplateResolvesAddressAndSkipsRecipientsWithoutAddress() {
        when(templateMapper.selectOne(any())).thenReturn(template("EMAIL", "zh-CN", "验证码", "您的验证码是 {code}"));
        NotificationService service = service(emailSender);

        NotificationSendResult result = service.send(command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com"),
                new NotificationRecipient("u2", null, null)));

        assertThat(result.isAccepted()).isTrue();
        assertThat(result.getChannels()).hasSize(1);
        NotificationSendResult.ChannelResult channel = result.getChannels().get(0);
        assertThat(channel.getChannel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(channel.getAccepted()).isEqualTo(1);
        assertThat(channel.getSkipped()).isEqualTo(1);
        assertThat(channel.getReason()).isEqualTo("missing address");

        ArgumentCaptor<RenderedMessage> msgCaptor = ArgumentCaptor.forClass(RenderedMessage.class);
        ArgumentCaptor<NotificationTarget> targetCaptor = ArgumentCaptor.forClass(NotificationTarget.class);
        verify(emailSender).send(targetCaptor.capture(), msgCaptor.capture());
        assertThat(targetCaptor.getValue().address()).isEqualTo("a@x.com");
        assertThat(msgCaptor.getValue().body()).isEqualTo("您的验证码是 1234");
        assertThat(msgCaptor.getValue().subject()).isEqualTo("验证码");
    }

    @Test
    void missingTemplateSkipsAllRecipients() {
        when(templateMapper.selectOne(any())).thenReturn(null);
        NotificationService service = service(emailSender);

        NotificationSendResult result = service.send(command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com")));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getChannels().get(0).getSkipped()).isEqualTo(1);
        assertThat(result.getChannels().get(0).getReason()).isEqualTo("template not found");
        verify(emailSender, never()).send(any(), any());
    }

    @Test
    void fallsBackToZhCnWhenRequestedLocaleMissing() {
        // 第一次（fr-FR）未命中，第二次（zh-CN）命中。
        when(templateMapper.selectOne(any()))
                .thenReturn(null)
                .thenReturn(template("EMAIL", "zh-CN", "验证码", "码 {code}"));
        NotificationService service = service(emailSender);

        NotificationSendCommand cmd = command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com"));
        cmd.setLocale("fr-FR");

        NotificationSendResult result = service.send(cmd);

        assertThat(result.getChannels().get(0).getAccepted()).isEqualTo(1);
        ArgumentCaptor<RenderedMessage> msgCaptor = ArgumentCaptor.forClass(RenderedMessage.class);
        verify(emailSender).send(any(), msgCaptor.capture());
        assertThat(msgCaptor.getValue().body()).isEqualTo("码 1234");
    }

    @Test
    void disabledChannelSkipsAll() {
        when(emailSender.enabled()).thenReturn(false);
        NotificationService service = service(emailSender);

        NotificationSendResult result = service.send(command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com")));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getChannels().get(0).getReason()).isEqualTo("channel disabled");
        verify(emailSender, never()).send(any(), any());
    }

    @Test
    void resolvesChannelsFromTemplatesWhenCommandChannelsEmpty() {
        when(templateMapper.selectList(any())).thenReturn(List.of(template("EMAIL", "zh-CN", "t", "b")));
        when(templateMapper.selectOne(any())).thenReturn(template("EMAIL", "zh-CN", "验证码", "码 {code}"));
        NotificationService service = service(emailSender);

        NotificationSendResult result = service.send(command(null,
                new NotificationRecipient("u1", null, "a@x.com")));

        assertThat(result.getChannels()).hasSize(1);
        assertThat(result.getChannels().get(0).getChannel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(result.getChannels().get(0).getAccepted()).isEqualTo(1);
    }

    @Test
    void rejectsBlankCommand() {
        NotificationService service = service(emailSender);
        assertThat(service.send(null).isAccepted()).isFalse();
        NotificationSendCommand noRecipients = command(List.of(NotificationChannel.EMAIL));
        noRecipients.setRecipients(List.of());
        assertThat(service.send(noRecipients).isAccepted()).isFalse();
    }

    // ==================== 持久化受理渠道（acceptInline） ====================

    private NotificationChannelSender inlineSmsSender(ChannelDeliveryResult result) {
        NotificationChannelSender sms = mock(NotificationChannelSender.class);
        when(sms.channel()).thenReturn(NotificationChannel.SMS);
        when(sms.enabled()).thenReturn(true);
        when(sms.acceptInline()).thenReturn(true);
        when(sms.send(any(), any())).thenReturn(result);
        return sms;
    }

    @Test
    void inlineSenderResultDrivesAcceptedCountAndCarriesContextAndExpiry() {
        when(templateMapper.selectOne(any())).thenReturn(template("SMS", "zh-CN", "", "码 {code}"));
        NotificationChannelSender sms = inlineSmsSender(ChannelDeliveryResult.success("task-1"));
        NotificationService service = service(sms);

        NotificationSendCommand cmd = command(List.of(NotificationChannel.SMS),
                new NotificationRecipient("u1", "13800138000", null));
        cmd.setExpireSeconds(300);
        cmd.setContext(Map.of("scene", "LOGIN"));

        NotificationSendResult result = service.send(cmd);

        assertThat(result.isAccepted()).isTrue();
        assertThat(result.getChannels().get(0).getAccepted()).isEqualTo(1);
        ArgumentCaptor<RenderedMessage> msg = ArgumentCaptor.forClass(RenderedMessage.class);
        verify(sms).send(any(), msg.capture());
        assertThat(msg.getValue().templateCode()).isEqualTo("verify.code");
        assertThat(msg.getValue().expireSeconds()).isEqualTo(300);
        assertThat(msg.getValue().context()).containsEntry("scene", "LOGIN");
    }

    @Test
    void inlineSenderFailureIsNotAcceptedAndReleasesIdempotencyKey() {
        when(templateMapper.selectOne(any())).thenReturn(template("SMS", "zh-CN", "", "码 {code}"));
        when(valueOps.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(true);
        NotificationChannelSender sms = inlineSmsSender(ChannelDeliveryResult.failed("outbox enqueue failed"));
        NotificationService service = service(sms);

        NotificationSendCommand cmd = command(List.of(NotificationChannel.SMS),
                new NotificationRecipient("u1", "13800138000", null));
        cmd.setIdempotencyKey("k-9");

        NotificationSendResult result = service.send(cmd);

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.isDuplicated()).isFalse();
        assertThat(result.getChannels().get(0).getAccepted()).isZero();
        assertThat(result.getChannels().get(0).getSkipped()).isEqualTo(1);
        assertThat(result.getChannels().get(0).getReason()).isEqualTo("outbox enqueue failed");
        // 幂等键回收:调用方重试不会被误判为重复
        verify(redisTemplate).delete("im:notify:idem:k-9");
    }

    @Test
    void asyncSenderKeepsIdempotencyKeyOnAccept() {
        when(templateMapper.selectOne(any())).thenReturn(template("EMAIL", "zh-CN", "t", "b"));
        when(valueOps.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(true);
        NotificationService service = service(emailSender);

        NotificationSendCommand cmd = command(List.of(NotificationChannel.EMAIL),
                new NotificationRecipient("u1", null, "a@x.com"));
        cmd.setIdempotencyKey("k-1");

        assertThat(service.send(cmd).isAccepted()).isTrue();
        verify(redisTemplate, never()).delete(any(String.class));
    }
}
