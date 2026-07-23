package com.xy.lucky.live.call;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMCallState;
import com.xy.lucky.live.mq.LiveDownlinkPublisher;
import com.xy.lucky.live.util.Daemons;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 把权威状态帧 {@code call.state} <b>直接</b>下发到参与者所在 connect 节点（不经 im-message 中转）。
 *
 * <p>推送经 {@link LiveDownlinkPublisher}（瞬时、只发在线端、不落离线库——通话状态过期即无意义），
 * 与 im-message 的在线推送同一套 Redis 注册表 + {@code IM-SERVER} 交换机机制，im-live 与 message 平级。
 * 短暂的 broker 抖动不能直接吞掉首个 INVITING，否则被叫永远看不到邀请；因此发布异常后按同一 seq 做
 * 有界重试，客户端以 callId+seq 天然去重、丢弃迟到旧帧。多线程允许某次发布超时时不阻塞其他通话，
 * 最终顺序由帧内 seq 收敛。用户不在线（push 返回 false）不重试；推送失败只告警，绝不反噬状态机。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallStateBroadcaster {

    private final LiveDownlinkPublisher downlinkPublisher;

    @Value("${lucky.im.live.call.state-push-max-attempts:3}")
    private int maxAttempts;

    @Value("${lucky.im.live.call.state-push-retry-delay-ms:300}")
    private long retryDelayMs;

    private final ScheduledExecutorService executor =
            Executors.newScheduledThreadPool(4, Daemons.factory("im-live-call-state"));

    /** 异步下发一帧；允许并发/重试造成物理乱序，接收端按 callId+seq 收敛。 */
    public void send(String userId, IMCallState frame) {
        if (userId == null || frame == null) {
            return;
        }
        try {
            executor.submit(() -> doSend(userId, frame, 1));
        } catch (Exception e) {
            log.warn("提交 call.state 推送任务失败: roomId={}, userId={}", frame.getRoomId(), userId, e);
        }
    }

    private void doSend(String userId, IMCallState frame, int attempt) {
        try {
            boolean delivered = downlinkPublisher.push(IMessageType.VIDEO_MESSAGE.getCode(), frame, userId);
            if (delivered) {
                log.debug("call.state 已下发: roomId={}, seq={}, state={}, to={}, attempt={}",
                        frame.getRoomId(), frame.getSeq(), frame.getSessionState(), userId, attempt);
            } else {
                // 用户不在线：通话状态过期即无意义，不重试（与旧口径一致）
                log.debug("call.state 目标不在线，丢弃: roomId={}, seq={}, state={}, to={}",
                        frame.getRoomId(), frame.getSeq(), frame.getSessionState(), userId);
            }
        } catch (Exception e) {
            int boundedMaxAttempts = Math.max(1, maxAttempts);
            if (attempt >= boundedMaxAttempts || executor.isShutdown()) {
                log.warn("call.state 下发最终失败: roomId={}, seq={}, state={}, to={}, attempts={}, err={}",
                        frame.getRoomId(), frame.getSeq(), frame.getSessionState(), userId, attempt, e.getMessage());
                return;
            }
            long delay = Math.max(1L, retryDelayMs) * attempt;
            log.warn("call.state 下发失败，准备重试: roomId={}, seq={}, state={}, to={}, attempt={}/{}, delayMs={}, err={}",
                    frame.getRoomId(), frame.getSeq(), frame.getSessionState(), userId,
                    attempt, boundedMaxAttempts, delay, e.getMessage());
            try {
                executor.schedule(() -> doSend(userId, frame, attempt + 1), delay, TimeUnit.MILLISECONDS);
            } catch (Exception scheduleError) {
                log.warn("call.state 重试任务提交失败: roomId={}, seq={}, to={}, err={}",
                        frame.getRoomId(), frame.getSeq(), userId, scheduleError.getMessage());
            }
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("停机 5s 内 call.state 推送队列未清空，剩余帧将丢失");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
