package com.xy.lucky.live.util;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * 单线程「尽力而为」执行器：把落库、下发等阻塞任务从信令线程卸载走，<b>失败只告警、绝不反噬信令</b>。
 *
 * <p>通话结束后的 CDR 归档（{@link com.xy.lucky.live.persistence.CallRecordArchiver}）与会话气泡下发
 * （{@link com.xy.lucky.live.persistence.CallMessageNotifier}）是同一套路：任务体自行吞异常，这里只兜
 * 「提交失败」；停机时排干已提交任务再退出（5s 上限），避免丢单。持有方在 {@code @PreDestroy} 里调 {@link #shutdown()}。</p>
 */
@Slf4j
public final class BestEffortExecutor {

    private final ExecutorService executor;
    private final String name;

    public BestEffortExecutor(String name) {
        this.name = name;
        this.executor = Executors.newSingleThreadExecutor(Daemons.factory(name));
    }

    /** 提交一个尽力而为任务（任务体应自行吞异常；此处只兜提交失败，如已停机）。 */
    public void submit(Runnable task) {
        try {
            executor.submit(task);
        } catch (RejectedExecutionException e) {
            log.warn("{} 提交任务失败（可能已停机），任务丢弃", name);
        }
    }

    /** 停机排干：已提交未执行的任务给 5s 跑完，超时则放弃（剩余任务丢失，仅告警）。 */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("停机 5s 内 {} 队列未清空，剩余任务将丢失", name);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
