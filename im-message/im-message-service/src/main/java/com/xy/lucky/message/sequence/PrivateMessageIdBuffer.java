package com.xy.lucky.message.sequence;

import com.xy.lucky.message.config.MessageRpcClients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 单聊消息 ID 本地预取缓冲：把发送热路径「每条一次 Leaf Dubbo 往返」摊薄成「每 {@code capacity} 条一次批量 RPC」。
 *
 * <p>雪花 ID 只要求全局唯一、不要求连续，预取段在进程重启时丢弃残余没有任何副作用，
 * 因此不需要 sequence 那样的分区亲和前提，天然安全。</p>
 *
 * <p>补充策略：低水位触发单飞异步补充；完全耗尽时调用方同步批量拉取（仍是 1 次 RPC 拿一批，
 * 不退化为逐条）。批量接口不可用（旧版 leaf）时降级逐条 {@code nextPrivateMessageId}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PrivateMessageIdBuffer {

    private final MessageRpcClients messageRpcClients;

    /** 每次批量预取的个数；{@code <=1} 关闭预取，退化为逐条 RPC（零风险开关）。 */
    @Value("${lucky.im.message.id-buffer.capacity:512}")
    private int capacity;

    /** 低水位：余量低于该值时触发异步补充。 */
    @Value("${lucky.im.message.id-buffer.low-watermark:128}")
    private int lowWatermark;

    private final ConcurrentLinkedQueue<String> buffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger();
    private final AtomicBoolean refilling = new AtomicBoolean();
    private final ExecutorService refillExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "private-msg-id-refill");
        t.setDaemon(true);
        return t;
    });

    public String next() {
        if (capacity <= 1) {
            return messageRpcClients.getBizIdService().nextPrivateMessageId();
        }
        String id = buffer.poll();
        if (id != null) {
            if (size.decrementAndGet() < lowWatermark) {
                triggerAsyncRefill();
            }
            return id;
        }
        // 完全耗尽：同步补一批再取（1 次 RPC 拿 capacity 个，非逐条）
        refillOnce();
        id = buffer.poll();
        if (id != null) {
            size.decrementAndGet();
            return id;
        }
        // 批量接口异常时的兜底：逐条取，保证发送不被预取器阻断
        return messageRpcClients.getBizIdService().nextPrivateMessageId();
    }

    private void triggerAsyncRefill() {
        if (refilling.compareAndSet(false, true)) {
            refillExecutor.execute(() -> {
                try {
                    refillOnce();
                } finally {
                    refilling.set(false);
                }
            });
        }
    }

    private void refillOnce() {
        try {
            List<String> ids = messageRpcClients.getBizIdService().nextPrivateMessageIds(capacity);
            if (ids != null && !ids.isEmpty()) {
                buffer.addAll(ids);
                size.addAndGet(ids.size());
            }
        } catch (Exception e) {
            // 旧版 leaf 无批量接口或抖动：不刷屏、由 next() 的逐条兜底扛住
            log.warn("批量预取消息 ID 失败，将逐条兜底: event=message.id-buffer action=refill status=degraded capacity={} buffered={} reason={}",
                    capacity, size.get(), e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        refillExecutor.shutdownNow();
    }
}
