package com.xy.lucky.push.notify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.push.domain.PushTemplatePo;
import com.xy.lucky.push.mapper.PushTemplateMapper;
import com.xy.lucky.push.notify.render.NotificationTemplateRenderer;
import com.xy.lucky.rpc.api.push.dto.NotificationRecipient;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 统一通知中心编排：幂等 → 定渠道 → 查模板（多语言兜底）→ 渲染 → 逐收件人解析地址 → 交渠道 sender 投递。
 *
 * <p>真实外呼类渠道交给异步线程池，避免阻塞调用方；持久化受理类渠道（{@link NotificationChannelSender#acceptInline()}，
 * 如 SMS 入 outbox）同步调用、结果如实计入返回值。同步返回的是<b>受理</b>结果（每渠道 accepted/skipped 计数），
 * 终端最终是否收到由各渠道自身链路（如 PUSH 的任务/流水、SMS 的发送记录）追踪。
 * 渠道扩展只需新增 {@link NotificationChannelSender} Bean。</p>
 */
@Slf4j
@Service
public class NotificationService {

    private static final String IDEM_PREFIX = "im:notify:idem:";
    private static final Duration IDEM_TTL = Duration.ofHours(24);
    private static final short STATUS_ENABLED = 1;
    private static final String DEFAULT_LOCALE = "zh-CN";
    private static final String FALLBACK_LOCALE = "en-US";

    private final PushTemplateMapper templateMapper;
    private final NotificationTemplateRenderer renderer;
    private final RedisTemplate<String, Object> redisTemplate;
    private final Executor executor;
    private final Map<NotificationChannel, NotificationChannelSender> senders =
            new EnumMap<>(NotificationChannel.class);

    public NotificationService(PushTemplateMapper templateMapper,
                               NotificationTemplateRenderer renderer,
                               RedisTemplate<String, Object> redisTemplate,
                               @Qualifier("pushDispatchExecutor") Executor executor,
                               List<NotificationChannelSender> channelSenders) {
        this.templateMapper = templateMapper;
        this.renderer = renderer;
        this.redisTemplate = redisTemplate;
        this.executor = executor;
        for (NotificationChannelSender sender : channelSenders) {
            this.senders.put(sender.channel(), sender);
        }
    }

    public NotificationSendResult send(NotificationSendCommand command) {
        NotificationSendResult result = new NotificationSendResult();
        if (command == null || !StringUtils.hasText(command.getTemplateCode())
                || CollectionUtils.isEmpty(command.getRecipients())) {
            result.setAccepted(false);
            return result;
        }

        // ① 幂等：同 key 只发一次。
        String idemKey = StringUtils.hasText(command.getIdempotencyKey())
                ? IDEM_PREFIX + command.getIdempotencyKey() : null;
        if (idemKey != null) {
            Boolean first = redisTemplate.opsForValue().setIfAbsent(idemKey, "1", IDEM_TTL);
            if (Boolean.FALSE.equals(first)) {
                result.setDuplicated(true);
                result.setAccepted(false);
                return result;
            }
        }

        // ② 渠道集：命令指定优先，否则取该模板已配置渠道全集。
        List<NotificationChannel> channels = resolveChannels(command);
        boolean anyAccepted = false;
        for (NotificationChannel channel : channels) {
            NotificationSendResult.ChannelResult channelResult = dispatchChannel(command, channel);
            result.getChannels().add(channelResult);
            anyAccepted = anyAccepted || channelResult.getAccepted() > 0;
        }
        result.setAccepted(anyAccepted);
        // ③ 一个渠道都没受理：释放幂等键，调用方重试（含 Dubbo failover）不会被误判为重复。
        if (!anyAccepted && idemKey != null) {
            releaseIdempotency(idemKey);
        }
        return result;
    }

    private void releaseIdempotency(String idemKey) {
        try {
            redisTemplate.delete(idemKey);
        } catch (Exception e) {
            log.warn("event=notify.idem.release.fail key={} err={}", idemKey, e.toString());
        }
    }

    private NotificationSendResult.ChannelResult dispatchChannel(NotificationSendCommand command,
                                                                 NotificationChannel channel) {
        NotificationSendResult.ChannelResult channelResult = new NotificationSendResult.ChannelResult(channel);

        NotificationChannelSender sender = senders.get(channel);
        if (sender == null) {
            return skipAll(channelResult, command.getRecipients().size(), "no sender for channel");
        }
        if (!sender.enabled()) {
            return skipAll(channelResult, command.getRecipients().size(), "channel disabled");
        }

        PushTemplatePo template = findTemplate(command.getTemplateCode(), channel, command.getLocale());
        if (template == null) {
            return skipAll(channelResult, command.getRecipients().size(), "template not found");
        }

        String subject = renderer.render(template.getTitleTemplate(), command.getVariables());
        String body = renderer.render(template.getBodyTemplate(), command.getVariables());
        String category = StringUtils.hasText(template.getCategory())
                ? template.getCategory()
                : (command.getCategory() == null ? null : command.getCategory().name());
        RenderedMessage message = new RenderedMessage(subject, body, template.getContentType(),
                category, command.getVariables(), template.getTemplateCode(), command.getContext(),
                command.getExpireSeconds());

        int accepted = 0;
        int skipped = 0;
        String reason = null;
        for (NotificationRecipient recipient : command.getRecipients()) {
            String address = resolveAddress(channel, recipient);
            if (!StringUtils.hasText(address)) {
                skipped++;
                if (reason == null) {
                    reason = "missing address";
                }
                continue;
            }
            NotificationTarget target = NotificationTarget.of(recipient.getUserId(), address);
            if (sender.acceptInline()) {
                // 持久化受理：同步执行，受理失败如实计入（调用方据此判定「已受理」是否可信）
                ChannelDeliveryResult delivery = deliver(sender, target, message);
                if (delivery.accepted()) {
                    accepted++;
                } else {
                    skipped++;
                    if (reason == null) {
                        reason = delivery.reason();
                    }
                }
                continue;
            }
            accepted++;
            executor.execute(() -> deliver(sender, target, message));
        }
        channelResult.setAccepted(accepted);
        channelResult.setSkipped(skipped);
        channelResult.setReason(reason);
        return channelResult;
    }

    /**
     * 投递单个目标；渠道实现内部已收口异常，这里只兜底记录并保证永不抛出、永不返回 null。
     */
    private ChannelDeliveryResult deliver(NotificationChannelSender sender, NotificationTarget target,
                                          RenderedMessage message) {
        try {
            ChannelDeliveryResult delivery = sender.send(target, message);
            if (delivery == null) {
                return ChannelDeliveryResult.failed("null delivery result");
            }
            if (!delivery.accepted()) {
                log.info("event=notify.deliver.skip channel={} userId={} reason={}",
                        sender.channel(), target.userId(), delivery.reason());
            }
            return delivery;
        } catch (Exception e) {
            log.warn("event=notify.deliver.error channel={} userId={} err={}",
                    sender.channel(), target.userId(), e.toString());
            return ChannelDeliveryResult.failed(e.toString());
        }
    }

    private List<NotificationChannel> resolveChannels(NotificationSendCommand command) {
        LinkedHashSet<NotificationChannel> channels = new LinkedHashSet<>();
        if (!CollectionUtils.isEmpty(command.getChannels())) {
            for (NotificationChannel channel : command.getChannels()) {
                if (channel != null) {
                    channels.add(channel);
                }
            }
            return new ArrayList<>(channels);
        }
        // 未指定：取该模板已配置渠道全集。
        List<PushTemplatePo> templates = templateMapper.selectList(new LambdaQueryWrapper<PushTemplatePo>()
                .select(PushTemplatePo::getChannel)
                .eq(PushTemplatePo::getTemplateCode, command.getTemplateCode())
                .eq(PushTemplatePo::getStatus, STATUS_ENABLED)
                .eq(PushTemplatePo::getDeleted, false));
        for (PushTemplatePo template : templates) {
            NotificationChannel channel = NotificationChannel.of(template.getChannel());
            if (channel != null) {
                channels.add(channel);
            }
        }
        return new ArrayList<>(channels);
    }

    /**
     * 查模板：语言优先，兜底 zh-CN，再兜底 en-US（复用 PushPayloadFactory 的兜底思路）。
     */
    private PushTemplatePo findTemplate(String templateCode, NotificationChannel channel, String locale) {
        String normalized = StringUtils.hasText(locale) ? locale.trim().replace('_', '-') : DEFAULT_LOCALE;
        PushTemplatePo template = findTemplateByLocale(templateCode, channel, normalized);
        if (template == null && !DEFAULT_LOCALE.equalsIgnoreCase(normalized)) {
            template = findTemplateByLocale(templateCode, channel, DEFAULT_LOCALE);
        }
        if (template == null && !FALLBACK_LOCALE.equalsIgnoreCase(normalized)) {
            template = findTemplateByLocale(templateCode, channel, FALLBACK_LOCALE);
        }
        return template;
    }

    private PushTemplatePo findTemplateByLocale(String templateCode, NotificationChannel channel, String locale) {
        return templateMapper.selectOne(new LambdaQueryWrapper<PushTemplatePo>()
                .eq(PushTemplatePo::getTemplateCode, templateCode)
                .eq(PushTemplatePo::getChannel, channel.name())
                .eq(PushTemplatePo::getLocale, locale)
                .eq(PushTemplatePo::getStatus, STATUS_ENABLED)
                .eq(PushTemplatePo::getDeleted, false)
                .orderByDesc(PushTemplatePo::getId)
                .last("limit 1"));
    }

    private String resolveAddress(NotificationChannel channel, NotificationRecipient recipient) {
        return switch (channel) {
            case PUSH, INBOX -> recipient.getUserId();
            case SMS -> recipient.getPhone();
            case EMAIL -> recipient.getEmail();
        };
    }

    private NotificationSendResult.ChannelResult skipAll(NotificationSendResult.ChannelResult channelResult,
                                                         int count, String reason) {
        channelResult.setAccepted(0);
        channelResult.setSkipped(count);
        channelResult.setReason(reason);
        return channelResult;
    }
}
