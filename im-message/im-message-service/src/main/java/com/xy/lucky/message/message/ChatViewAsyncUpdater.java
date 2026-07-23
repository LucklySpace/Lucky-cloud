package com.xy.lucky.message.message;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 会话视图（摘要 + 未读数）异步刷写器：把发送热路径上的「每条消息 2×N 次视图回写 RPC」挪出同步链路。
 *
 * <p>视图是最终一致的衍生数据（未读数在 DB 侧原子自增，摘要以最后写入为准），不参与消息可靠性；
 * 但同一会话的摘要必须按消息顺序写入，否则晚到的旧摘要会覆盖新摘要。
 * 因此按 {@code sessionId} 条带化到固定单线程，保证会话内有序、跨会话并行。</p>
 *
 * <p>队列打满时用 {@link ThreadPoolExecutor.CallerRunsPolicy} 回退到调用线程同步执行——
 * 既不丢未读数，又形成天然背压。</p>
 */
@Slf4j
@Component
public class ChatViewAsyncUpdater {

    /** 是否启用异步刷写；关闭则所有提交都在调用线程同步执行（等价旧行为）。 */
    @Value("${lucky.im.message.chat-view.async-enabled:true}")
    private boolean asyncEnabled;

    @Value("${lucky.im.message.chat-view.stripes:4}")
    private int stripeCount;

    @Value("${lucky.im.message.chat-view.queue-capacity:20000}")
    private int queueCapacity;

    private volatile ThreadPoolExecutor[] stripes;

    private ThreadPoolExecutor[] stripes() {
        ThreadPoolExecutor[] local = stripes;
        if (local == null) {
            synchronized (this) {
                if (stripes == null) {
                    int n = Math.max(1, stripeCount);
                    ThreadPoolExecutor[] created = new ThreadPoolExecutor[n];
                    for (int i = 0; i < n; i++) {
                        final int idx = i;
                        created[i] = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                                new LinkedBlockingQueue<>(Math.max(1000, queueCapacity)),
                                r -> {
                                    Thread t = new Thread(r, "chat-view-writer-" + idx);
                                    t.setDaemon(true);
                                    return t;
                                },
                                new ThreadPoolExecutor.CallerRunsPolicy());
                    }
                    stripes = created;
                }
                local = stripes;
            }
        }
        return local;
    }

    /**
     * 提交一次视图刷写；同一 {@code sessionId} 串行执行保证摘要有序。
     */
    public void submit(Long sessionId, Runnable task) {
        if (!asyncEnabled) {
            runSafely(task);
            return;
        }
        ThreadPoolExecutor[] pool = stripes();
        int idx = (int) (Math.floorMod(sessionId == null ? 0L : sessionId, pool.length));
        pool[idx].execute(() -> runSafely(task));
    }

    private void runSafely(Runnable task) {
        try {
            task.run();
        } catch (Exception e) {
            // 视图刷写失败不影响消息主链路；同会话下一条消息会带来更新的摘要
            log.warn("会话视图刷写失败(忽略): {}", e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        ThreadPoolExecutor[] local = stripes;
        if (local != null) {
            for (ThreadPoolExecutor executor : local) {
                executor.shutdown();
            }
        }
    }
}
