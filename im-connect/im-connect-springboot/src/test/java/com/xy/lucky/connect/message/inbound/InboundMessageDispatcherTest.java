package com.xy.lucky.connect.message.inbound;

import com.xy.lucky.connect.mq.RabbitMQService;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class InboundMessageDispatcherTest {

    @Test
    void disabledDispatcherProcessesInCallerThread() {
        RecordingProcessor processor = new RecordingProcessor();
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(false);
        InboundMessageDispatcher dispatcher = new InboundMessageDispatcher(properties, processor);

        boolean accepted = dispatcher.dispatch(mock(ChannelHandlerContext.class), message("req-1"), "u1", IMessageType.SINGLE_MESSAGE);

        assertThat(accepted).isTrue();
        assertThat(processor.requestIds()).containsExactly("req-1");
    }

    @Test
    void enabledDispatcherProcessesAsynchronously() throws Exception {
        RecordingProcessor processor = new RecordingProcessor();
        processor.expect(1);
        InboundMessageDispatcher dispatcher = dispatcher(1, 1024, processor);
        dispatcher.start();
        try {
            boolean accepted = dispatcher.dispatch(mock(ChannelHandlerContext.class), message("req-1"), "u1", IMessageType.SINGLE_MESSAGE);

            assertThat(accepted).isTrue();
            assertThat(processor.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(processor.requestIds()).containsExactly("req-1");
        } finally {
            dispatcher.stop();
        }
    }

    @Test
    void sameConversationKeepsPublishOrderWithinShard() throws Exception {
        RecordingProcessor processor = new RecordingProcessor();
        int count = 200;
        processor.expect(count);
        InboundMessageDispatcher dispatcher = dispatcher(4, 1024, processor);
        dispatcher.start();
        try {
            for (int i = 0; i < count; i++) {
                boolean accepted = dispatcher.dispatch(
                        mock(ChannelHandlerContext.class),
                        singleConversationMessage("req-" + i, "u1", "u2"),
                        "u1",
                        IMessageType.SINGLE_MESSAGE
                );
                assertThat(accepted).isTrue();
            }

            assertThat(processor.await(3, TimeUnit.SECONDS)).isTrue();
            List<String> expected = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                expected.add("req-" + i);
            }
            assertThat(processor.requestIds()).containsExactlyElementsOf(expected);
        } finally {
            dispatcher.stop();
        }
    }

    @Test
    void fullQueueRejectsImmediately() throws Exception {
        BlockingProcessor processor = new BlockingProcessor();
        InboundMessageDispatcher dispatcher = dispatcher(1, 1024, processor);
        dispatcher.start();
        try {
            assertThat(dispatcher.dispatch(mock(ChannelHandlerContext.class), message("head"), "u1", IMessageType.SINGLE_MESSAGE))
                    .isTrue();
            assertThat(processor.awaitEntered()).isTrue();

            boolean rejected = false;
            for (int i = 0; i < 2000; i++) {
                boolean accepted = dispatcher.dispatch(
                        mock(ChannelHandlerContext.class),
                        message("burst-" + i),
                        "u1",
                        IMessageType.SINGLE_MESSAGE
                );
                if (!accepted) {
                    rejected = true;
                    break;
                }
            }

            assertThat(rejected).isTrue();
        } finally {
            processor.release();
            dispatcher.stop();
        }
    }

    @Test
    void concurrentPublishHighVolume_isAcceptedAndProcessedOnce() throws Exception {
        int producers = 8;
        int perProducer = 5_000;
        int total = producers * perProducer;
        CountingProcessor processor = new CountingProcessor(total);
        InboundMessageDispatcher dispatcher = dispatcher(8, 65_536, processor);
        ExecutorService pool = Executors.newFixedThreadPool(producers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(producers);
        AtomicReference<Throwable> firstError = new AtomicReference<>();

        dispatcher.start();
        try {
            for (int p = 0; p < producers; p++) {
                int producer = p;
                pool.execute(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perProducer; i++) {
                            String requestId = "p" + producer + "-" + i;
                            boolean accepted = dispatcher.dispatch(
                                    mock(ChannelHandlerContext.class),
                                    singleConversationMessage(requestId, "u" + producer, "u" + i),
                                    "u" + producer,
                                    IMessageType.SINGLE_MESSAGE
                            );
                            assertThat(accepted).as("requestId=%s", requestId).isTrue();
                        }
                    } catch (Throwable e) {
                        firstError.compareAndSet(null, e);
                    } finally {
                        done.countDown();
                    }
                });
            }

            start.countDown();

            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(firstError.get()).isNull();
            assertThat(processor.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(processor.seenSize()).isEqualTo(total);
        } finally {
            pool.shutdownNow();
            dispatcher.stop();
        }
    }

    /**
     * 空闲的分片线程必须阻塞等待，而不是自旋。曾因 Disruptor 的 YieldingWaitStrategy
     * 在零流量下吃满每个分片一个 CPU 核，这里以实测 CPU 时间守住该不变量。
     */
    @Test
    void idleShardThreadsConsumeNoCpu() throws Exception {
        ThreadMXBean threadMx = ManagementFactory.getThreadMXBean();
        int shards = 8;
        InboundMessageDispatcher dispatcher = dispatcher(shards, 1024, new RecordingProcessor());
        dispatcher.start();
        try {
            Thread.sleep(100); // 等分片线程起来并进入等待

            long idleMillis = 500;
            long before = shardThreadCpuNanos(threadMx);
            Thread.sleep(idleMillis);
            long cpuNanos = shardThreadCpuNanos(threadMx) - before;

            // 自旋实现在此窗口会消耗 shards × idleMillis（8×500ms = 4s）量级的 CPU；阻塞实现接近 0
            assertThat(TimeUnit.NANOSECONDS.toMillis(cpuNanos))
                    .as("%d 个空闲分片线程在 %dms 内消耗的 CPU 时间", shards, idleMillis)
                    .isLessThan(idleMillis / 5);
        } finally {
            dispatcher.stop();
        }
    }

    private long shardThreadCpuNanos(ThreadMXBean threadMx) {
        long total = 0;
        for (long threadId : threadMx.getAllThreadIds()) {
            var info = threadMx.getThreadInfo(threadId);
            if (info != null && info.getThreadName().startsWith("im-connect-inbound-")) {
                long cpu = threadMx.getThreadCpuTime(threadId);
                if (cpu > 0) {
                    total += cpu;
                }
            }
        }
        return total;
    }

    @Test
    void shardCountIsClampedToSaneRange() {
        assertThat(InboundMessageDispatcher.normalizeShardCount(0)).isEqualTo(1);
        assertThat(InboundMessageDispatcher.normalizeShardCount(-8)).isEqualTo(1);
        assertThat(InboundMessageDispatcher.normalizeShardCount(4)).isEqualTo(4);
        assertThat(InboundMessageDispatcher.normalizeShardCount(1024)).isEqualTo(64);
        assertThat(new InboundDispatcherProperties().getShards()).isBetween(2, 8);
    }

    @Test
    void queueCapacityIsClampedToSaneRange() {
        assertThat(InboundMessageDispatcher.normalizeQueueCapacity(0)).isEqualTo(64);
        assertThat(InboundMessageDispatcher.normalizeQueueCapacity(2048)).isEqualTo(2048);
        assertThat(InboundMessageDispatcher.normalizeQueueCapacity(1 << 20)).isEqualTo(65536);
    }

    private InboundMessageDispatcher dispatcher(int shards, int queueCapacity, ClientUpstreamMessageProcessor processor) {
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(true);
        properties.setShards(shards);
        properties.setQueueCapacity(queueCapacity);
        return new InboundMessageDispatcher(properties, processor);
    }

    private IMessageWrap<Object> message(String requestId) {
        return IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId(requestId)
                .data(Map.of("fromId", "u1", "toId", "u2", "content", requestId))
                .build();
    }

    private IMessageWrap<Object> singleConversationMessage(String requestId, String fromId, String toId) {
        Map<String, Object> data = new HashMap<>();
        data.put("fromId", fromId);
        data.put("toId", toId);
        data.put("content", requestId);
        return IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId(requestId)
                .data(data)
                .build();
    }

    private static class RecordingProcessor extends ClientUpstreamMessageProcessor {

        private final List<String> requestIds = new CopyOnWriteArrayList<>();
        private CountDownLatch latch = new CountDownLatch(0);

        RecordingProcessor() {
            super(mock(RabbitMQService.class));
        }

        void expect(int count) {
            latch = new CountDownLatch(count);
        }

        boolean await(long timeout, TimeUnit unit) throws InterruptedException {
            return latch.await(timeout, unit);
        }

        List<String> requestIds() {
            return requestIds;
        }

        @Override
        public void process(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
            requestIds.add(message.getRequestId());
            latch.countDown();
        }
    }

    private static class BlockingProcessor extends ClientUpstreamMessageProcessor {

        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        BlockingProcessor() {
            super(mock(RabbitMQService.class));
        }

        boolean awaitEntered() throws InterruptedException {
            return entered.await(2, TimeUnit.SECONDS);
        }

        void release() {
            release.countDown();
        }

        @Override
        public void process(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
            entered.countDown();
            try {
                release.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static class CountingProcessor extends ClientUpstreamMessageProcessor {

        private final CountDownLatch latch;
        private final Set<String> seen = ConcurrentHashMap.newKeySet();

        CountingProcessor(int expected) {
            super(mock(RabbitMQService.class));
            this.latch = new CountDownLatch(expected);
        }

        boolean await(long timeout, TimeUnit unit) throws InterruptedException {
            return latch.await(timeout, unit);
        }

        int seenSize() {
            return seen.size();
        }

        @Override
        public void process(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
            seen.add(message.getRequestId());
            latch.countDown();
        }
    }
}
