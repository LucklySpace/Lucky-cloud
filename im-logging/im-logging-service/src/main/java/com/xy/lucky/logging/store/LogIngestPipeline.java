package com.xy.lucky.logging.store;

import com.lmax.disruptor.BlockingWaitStrategy;
import com.lmax.disruptor.EventHandler;
import com.lmax.disruptor.EventTranslatorOneArg;
import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.dsl.ProducerType;
import com.xy.lucky.logging.config.LoggingServiceProperties;
import com.xy.lucky.logging.service.LogAnalysisService;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 极致性能日志摄取管道:LMAX Disruptor 无锁环形队列(不引入 MQ)。
 *
 * <p>相比有界阻塞队列,Disruptor 是<b>无锁</b>发布 + <b>预分配</b>环形槽(稳态零 GC),多生产者
 * (各 HTTP 摄取线程)并发发布几乎无争用;单一<b>批消费者</b>借 {@code endOfBatch} 自然攒批——
 * 追平即冲刷(低延迟)、突发时攒到 {@code batchSize} 冲刷(大批利于列式写),对标 Log4j2 AsyncLogger。
 * 等待策略用 {@link BlockingWaitStrategy}(空闲不空转、<b>低消耗</b>),环满 {@code tryPublish} 直接丢弃计数
 * (<b>高可用</b>:永不阻塞摄取、永不 OOM),落库异常只丢本批、不中断消费者。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogIngestPipeline implements SmartLifecycle {

    private static final EventTranslatorOneArg<LogEvent, LogRecordVo> TRANSLATOR =
            (event, sequence, record) -> event.record = record;

    private final LoggingServiceProperties properties;
    private final LogStore logStore;
    private final LogAnalysisService analysisService;

    private volatile boolean running = false;
    private volatile RingBuffer<LogEvent> ringBuffer;
    private Disruptor<LogEvent> disruptor;
    private final AtomicLong dropped = new AtomicLong();

    /** 环形槽:仅持有一条日志引用(消费后置空以释放 GC)。 */
    static final class LogEvent {
        LogRecordVo record;
    }

    public boolean isEnabled() {
        return properties.getPipeline().isEnabled();
    }

    /** 发布到环形队列;环满即丢弃并计数(非阻塞)。返回是否发布成功(调用方据此直写兜底)。 */
    public boolean offer(LogRecordVo record) {
        RingBuffer<LogEvent> rb = ringBuffer;
        if (rb == null || record == null) {
            return false;
        }
        if (!rb.tryPublishEvent(TRANSLATOR, record)) {
            long n = dropped.incrementAndGet();
            if (n == 1 || n % 1000 == 0) {
                log.warn("日志摄取管道过载丢弃: event=logging.pipeline action=offer status=dropped dropped={} ringSize={}",
                        n, rb.getBufferSize());
            }
            return false;
        }
        return true;
    }

    public long getDropped() {
        return dropped.get();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void start() {
        LoggingServiceProperties.Pipeline p = properties.getPipeline();
        if (!p.isEnabled() || running) {
            return;
        }
        int ringSize = ceilingPow2(Math.max(1024, p.getRingBufferSize()));
        disruptor = new Disruptor<>(
                LogEvent::new,
                ringSize,
                r -> {
                    Thread t = new Thread(r, "log-ingest-disruptor");
                    t.setDaemon(true);
                    return t;
                },
                ProducerType.MULTI,
                new BlockingWaitStrategy());
        disruptor.handleEventsWith(new BatchingHandler(Math.max(1, p.getBatchSize())));
        ringBuffer = disruptor.start();
        running = true;
        log.info("日志摄取管道启动: event=logging.pipeline action=start status=success ringSize={} batchSize={}",
                ringSize, p.getBatchSize());
    }

    /** 单一批消费者:endOfBatch 或攒满即冲刷。 */
    private final class BatchingHandler implements EventHandler<LogEvent> {
        private final int batchSize;
        private final List<LogRecordVo> batch;

        BatchingHandler(int batchSize) {
            this.batchSize = batchSize;
            this.batch = new ArrayList<>(batchSize);
        }

        @Override
        public void onEvent(LogEvent event, long sequence, boolean endOfBatch) {
            LogRecordVo record = event.record;
            event.record = null; // 及时释放引用,避免环形槽长期持有
            if (record != null) {
                batch.add(record);
            }
            if (batch.size() >= batchSize || (endOfBatch && !batch.isEmpty())) {
                flush();
            }
        }

        private void flush() {
            try {
                logStore.saveBatch(batch);
                for (LogRecordVo r : batch) {
                    try {
                        analysisService.aggregate(r);
                    } catch (Exception ignore) {
                        // 聚合旁路,失败不影响落库
                    }
                }
            } catch (Exception e) {
                // 落库失败只丢本批,绝不中断消费者(否则管道整体停摆)
                log.error("日志批量落库失败: event=logging.pipeline action=flush status=failed droppedBatchSize={}",
                        batch.size(), e);
            } finally {
                batch.clear();
            }
        }
    }

    @Override
    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        ringBuffer = null; // 停止后新 offer 走直写兜底
        try {
            disruptor.shutdown(5, TimeUnit.SECONDS); // 排空在途事件
        } catch (Exception e) {
            disruptor.halt();
            log.warn("日志摄取管道关闭超时: event=logging.pipeline action=stop status=halted reason={}", e.getMessage());
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** 向上取整到 2 的幂(Disruptor 环形容量要求)。 */
    static int ceilingPow2(int x) {
        if (x <= 1) {
            return 1;
        }
        return Integer.highestOneBit(x - 1) << 1;
    }
}
