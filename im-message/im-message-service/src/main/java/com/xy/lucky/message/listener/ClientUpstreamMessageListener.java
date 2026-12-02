package com.xy.lucky.message.listener;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.*;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.message.config.MessageRabbitConstants;
import com.xy.lucky.message.domain.dto.SendFailureNotice;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

/**
 * 消费 connect 模块上行消息并转交消息业务服务处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClientUpstreamMessageListener {

    private final MessageService messageService;
    private final MessageLifecycleOrchestrator messageLifecycleOrchestrator;
    private final Map<IMessageType, BiConsumer<IMessageWrap<Object>, String>> handlerMap = new EnumMap<>(IMessageType.class);

    /** 上行业务类型失败时统一回推发送方，客户端按 requestId 关联。 */
    private static final Set<IMessageType> FAILURE_NOTIFY_TYPES =
            EnumSet.of(
                    IMessageType.SINGLE_MESSAGE,
                    IMessageType.GROUP_MESSAGE,
                    IMessageType.GROUP_OPERATION,
                    IMessageType.MESSAGE_OPERATION,
                    IMessageType.ACK
            );

    @Value("${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    /**
     * 保序降级告警的最小打印间隔，避免每条消息刷屏。
     */
    private static final long DEGRADED_WARN_INTERVAL_MS = 60_000L;
    private final AtomicLong lastDegradedWarnAt = new AtomicLong(0L);
    @Value("${lucky.im.message.partition.affinity-enabled:false}")
    private boolean partitionAffinityEnabled;

    public void onUpstreamMessage(String body) {
        warnIfOrderingDegraded();
        handle(body);
    }

    /**
     * 探测「上行保序静默失效」：亲和开启时本监听器<b>只订阅老单队列</b>
     * （见 {@code RabbitTopologyConfig.upstreamQueueNames}），因此这里收到任何消息，
     * 都意味着 connect 侧没有按会话键投递到分区队列——分区队列空转，会话内顺序传导不到消费端。
     *
     * <p>两侧配置分处不同进程且可被 Nacos 远程覆盖，无法在启动期互校，故以运行时探测兜底。</p>
     */
    private void warnIfOrderingDegraded() {
        if (!partitionAffinityEnabled) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = lastDegradedWarnAt.get();
        if (now - last < DEGRADED_WARN_INTERVAL_MS || !lastDegradedWarnAt.compareAndSet(last, now)) {
            return;
        }
        log.warn("上行保序已降级: event=message.ordering action=detect status=degraded queue={} reason=partition_affinity_mismatch",
                upstreamQueueName);
    }

    /**
     * 上行消息处理的<b>唯一入口</b>：静态 {@code @RabbitListener} 与分区亲和的动态容器共用此方法，
     * 保证两条消费路径解码/分发/失败回推逻辑完全一致。
     */
    public void handle(String body) {
        IMessageWrap<Object> wrap = JacksonUtils.parseObject(body, IMessageWrap.class);
        if (wrap == null || wrap.getCode() == null) {
            log.warn("上行消息解析失败: event=message.upstream action=parse status=failed queue={} payloadSize={} reason=empty_wrap_or_code",
                    upstreamQueueName, payloadSize(body));
            return;
        }

        IMessageType messageType = IMessageType.getByCode(wrap.getCode());
        if (messageType == null) {
            log.warn("上行消息类型未知: event=message.upstream action=route status=skipped queue={} code={} requestId={} payloadSize={}",
                    upstreamQueueName, wrap.getCode(), wrap.getRequestId(), payloadSize(body));
            return;
        }

        String fromId = Optional.ofNullable(wrap.getMetadata()).map(m -> m.get("fromId")).orElse(null);
        if (!StringUtils.hasText(fromId)) {
            fromId = Optional.ofNullable(wrap.getMetadata()).map(m -> m.get("fromUserId")).orElse(null);
        }
        BiConsumer<IMessageWrap<Object>, String> handler = handlerMap.get(messageType);
        if (handler == null) {
            log.debug("忽略不支持的上行消息类型: event=message.upstream action=ignore status=skipped type={} requestId={}",
                    messageType, wrap.getRequestId());
            return;
        }
        invokeSafely(messageType, wrap, fromId, handler);
    }

    /**
     * 构建消息类型到处理器的映射，避免 switch 逻辑持续膨胀。
     */
    @PostConstruct
    void initHandlers() {
        handlerMap.put(IMessageType.SINGLE_MESSAGE, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMSingleMessage.class, messageService::sendSingleMessage));
        handlerMap.put(IMessageType.GROUP_MESSAGE, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMGroupMessage.class, messageService::sendGroupMessage));
        // 呼叫信令(VIDEO_MESSAGE)不再经此上行：connect 直投 im-live（IM-LIVE 路由键），与消息类分流。
        handlerMap.put(IMessageType.GROUP_OPERATION, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMGroupAction.class, messageService::sendGroupAction));
        handlerMap.put(IMessageType.MESSAGE_OPERATION, (wrap, fromId) -> decodeAndConsume(wrap, fromId, IMessageAction.class, messageService::handleMessageAction));
        // 业务 ACK：客户端确认已收到消息（userId 取自上行 metadata/fromId，避免伪造）
        handlerMap.put(IMessageType.ACK, this::consumeAck);
    }

    private void consumeAck(IMessageWrap<Object> wrap, String fromId) {
        if (!StringUtils.hasText(fromId)) {
            return;
        }
        Map<String, Object> map = JacksonUtils.parseObject(wrap.getData(), Map.class);
        if (map == null) {
            return;
        }
        Object mid = map.get("messageId");
        if (mid == null) {
            return;
        }
        String messageId = String.valueOf(mid);
        if (!StringUtils.hasText(messageId)) {
            return;
        }
        messageService.acknowledge(messageId, fromId);
    }

    /**
     * 业务拒绝（{@link GlobalException} 及其子类：禁言/非好友/风控/非群成员/敏感词等）与基础设施异常分流：
     * <ul>
     *   <li>业务拒绝是<b>确定性</b>结果，重试只会得到同样的拒绝——回推 SEND_FAILED 后<b>不再抛出</b>，
     *       避免容器按失败重投同一条上行、让发送方反复收到同一 requestId 的失败信令并阻塞分区消费；WARN 不打栈。</li>
     *   <li>非业务异常（DB/Redis/RPC 抖动）才 rethrow 交给容器重试，保持 at-least-once。</li>
     * </ul>
     */
    private void invokeSafely(IMessageType messageType,
                              IMessageWrap<Object> wrap,
                              String fromId,
                              BiConsumer<IMessageWrap<Object>, String> handler) {
        try {
            handler.accept(wrap, fromId);
        } catch (GlobalException e) {
            log.warn("上行消息被业务拒绝: event=message.upstream action=handle status=rejected type={} requestId={} fromId={} code={} reason={}",
                    messageType, wrap.getRequestId(), fromId, e.getCode(), e.getMessage());
            notifySenderOnFailure(messageType, wrap, fromId, e);
        } catch (Exception e) {
            log.error("处理上行消息失败: event=message.upstream action=handle status=failed type={} requestId={} fromId={} reason={}",
                    messageType, wrap.getRequestId(), fromId, e.getMessage(), e);
            notifySenderOnFailure(messageType, wrap, fromId, e);
            throw e;
        }
    }

    /**
     * 上行业务处理失败时，向发送方回推 SEND_FAILED 信令（带原 requestId + 原因），
     * 使客户端可 reject 对应的发送 Promise 并提示用户，弥补异步 MQ 链路缺失的同步错误反馈。
     */
    private void notifySenderOnFailure(IMessageType messageType,
                                       IMessageWrap<Object> wrap,
                                       String fromId,
                                       Exception cause) {
        if (!FAILURE_NOTIFY_TYPES.contains(messageType) || !StringUtils.hasText(fromId)) {
            return;
        }
        String requestId = wrap.getRequestId();
        if (!StringUtils.hasText(requestId)) {
            return;
        }
        SendFailureNotice notice = new SendFailureNotice(
                requestId,
                wrap.getCode(),
                cause.getMessage(),
                System.currentTimeMillis()
        );
        try {
            messageLifecycleOrchestrator.pushRealtimeToUser(IMessageType.SEND_FAILED.getCode(), notice, fromId);
        } catch (Exception ex) {
            log.warn("回推发送失败信令异常: event=message.upstream action=push-failed status=failed requestId={} fromId={} reason={}",
                    requestId, fromId, ex.getMessage(), ex);
        }
    }

    /**
     * 统一解码并补齐 fromId，保证客户端不可伪造发送者身份。
     */
    private <T extends IMessage> void decodeAndConsume(IMessageWrap<Object> wrap,
                                                       String fromId,
                                                       Class<T> targetClass,
                                                       java.util.function.Consumer<T> consumer) {
        T message = JacksonUtils.parseObject(wrap.getData(), targetClass);
        if (message == null) {
            log.warn("上行消息体解析失败: event=message.upstream action=parse-data status=failed type={} requestId={} targetClass={}",
                    wrap.getCode(), wrap.getRequestId(), targetClass.getSimpleName());
            return;
        }
        if (StringUtils.hasText(fromId)) {
            message.setFromId(fromId);
        }
        if (!StringUtils.hasText(message.getMessageTempId()) && StringUtils.hasText(wrap.getRequestId())) {
            message.setMessageTempId(wrap.getRequestId());
        }
        consumer.accept(message);
    }

    private int payloadSize(String payload) {
        return payload == null ? 0 : payload.length();
    }
}
