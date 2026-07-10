package com.xy.lucky.message.message.outbox;

import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.rpc.api.database.outbox.ImOutboxDubboService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Outbox 批量写入器（group commit）。
 * <p>
 * 把多个并发 {@code createPending} 的单条 INSERT 攒批为一次 {@code createBatch}，
 * 摊薄「每消息一次 DB 往返」这一热路径最硬的吞吐瓶颈。
 * <p>
 * <b>关键：仍保持「持久化后再发布」不变量</b>——{@link #submit} 会阻塞到本条所在批次真正落库才返回，
 * 因此调用方（enqueueDispatch）拿到成功后才会去 offerDispatch/publish，崩溃恢复语义不变。
 * outboxId 由本地发号器生成、不依赖 DB 自增，故可先出 ID 再攒批入库。
 * 队列满时退化为单条插入（背压），关闭时兜底 flush 残留，避免调用方永久阻塞。
 */
@Slf4j
@Component
public class OutboxBatchInserter {

    @DubboReference
    private ImOutboxDubboService outboxDubboService;

    @Value("${lucky.im.message.dispatch.outbox-batch.enabled:true}")
    private boolean enabled;

    @Value("${lucky.im.message.dispatch.outbox-batch.batch-size:256}")
    private int batchSize;

    @Value("${lucky.im.message.dispatch.outbox-batch.flush-interval-ms:20}")
    private long flushIntervalMs;

    @Value("${lucky.im.message.dispatch.outbox-batch.max-wait-ms:3000}")
    private long maxWaitMs;

    @Value("${lucky.im.message.dispatch.outbox-batch.queue-capacity:20000}")
    private int queueCapacity;

    private BlockingQueue<Entry> queue;
    private volatile boolean running = false;
    private Thread flusher;

    private record Entry(ImOutboxPo po, CompletableFuture<Boolean> done) {
    }

    @PostConstruct
    public void init() {
        if (!enabled) {
            log.info("Outbox 批量写入未启用，走单条插入");
            return;
        }
        queue = new LinkedBlockingQueue<>(Math.max(1000, queueCapacity));
        running = true;
        flusher = new Thread(this::flushLoop, "outbox-batch-flusher");
        flusher.setDaemon(true);
        flusher.start();
        log.info("Outbox 批量写入器启动: batchSize={}, flushIntervalMs={}, maxWaitMs={}",
                Math.max(1, batchSize), Math.max(1, flushIntervalMs), Math.max(500, maxWaitMs));
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        if (flusher != null) {
            flusher.interrupt();
        }
        // 兜底：把队列残留的攒批落库并唤醒等待者，避免调用方永久阻塞
        drainAndFlushRemaining();
    }

    /**
     * 提交一条 outbox 记录，阻塞到其所在批次落库。
     *
     * @return 是否成功落库
     */
    public boolean submit(ImOutboxPo po) {
        if (!enabled || queue == null || !running) {
            return createSingle(po);
        }
        CompletableFuture<Boolean> done = new CompletableFuture<>();
        if (!queue.offer(new Entry(po, done))) {
            // 背压：队列满 → 退化单条插入，既不阻塞也不丢
            return createSingle(po);
        }
        try {
            return Boolean.TRUE.equals(done.get(Math.max(500, maxWaitMs), TimeUnit.MILLISECONDS));
        } catch (TimeoutException e) {
            log.warn("Outbox 批量落库超时，outboxId={}（该记录仍可能落库，由补投兜底）", po.getId());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            return false;
        }
    }

    private void flushLoop() {
        int size = Math.max(1, batchSize);
        long interval = Math.max(1, flushIntervalMs);
        while (running) {
            try {
                Entry first = queue.poll(interval, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                List<Entry> batch = new ArrayList<>(size);
                batch.add(first);
                // 立即收拢当前已排队的其余项（高负载下自然攒批，低负载下几乎不增延迟）
                queue.drainTo(batch, size - 1);
                flush(batch);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.error("Outbox 批量落库循环异常", e);
            }
        }
    }

    private void drainAndFlushRemaining() {
        if (queue == null) {
            return;
        }
        List<Entry> batch = new ArrayList<>();
        queue.drainTo(batch);
        if (!batch.isEmpty()) {
            flush(batch);
        }
    }

    private void flush(List<Entry> batch) {
        List<ImOutboxPo> pos = new ArrayList<>(batch.size());
        for (Entry e : batch) {
            pos.add(e.po());
        }
        boolean ok;
        try {
            ok = Boolean.TRUE.equals(outboxDubboService.createBatch(pos));
        } catch (Exception e) {
            log.error("Outbox createBatch 失败: size={}, err={}", pos.size(), e.getMessage());
            ok = false;
        }
        for (Entry e : batch) {
            e.done().complete(ok);
        }
    }

    private boolean createSingle(ImOutboxPo po) {
        try {
            return Boolean.TRUE.equals(outboxDubboService.create(po));
        } catch (Exception e) {
            log.error("Outbox 单条插入失败: outboxId={}, err={}", po.getId(), e.getMessage());
            return false;
        }
    }
}
