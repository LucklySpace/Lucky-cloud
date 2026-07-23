package com.xy.lucky.message.loadtest;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.RedisOfflineMessageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实基础设施消息压测入口。默认关闭，避免普通单测误触发外部依赖。
 *
 * <p>RabbitMQ 场景验证 persistent publish -> publisher confirm -> manual consumer ACK，
 * 并以序号和 CRC32 核对丢失、重复和数据损坏；可按固定间隔 NACK+requeue 验证至少一次重投。</p>
 *
 * <p>Redis 场景直接调用生产 {@link RedisOfflineMessageService}，验证并发 store -> FIFO pull -> ACK 删除，
 * 并核对每个用户的消息序号、残留和数据完整性。</p>
 */
@EnabledIfSystemProperty(named = "lt.enabled", matches = "true")
class MessageChainLoadTest {

    @Test
    void runSelectedScenario() throws Exception {
        String scenario = property("lt.scenario", "rabbit").toLowerCase(Locale.ROOT);
        switch (scenario) {
            case "rabbit" -> runRabbit();
            case "redis" -> runRedis();
            default -> throw new IllegalArgumentException("lt.scenario 仅支持 rabbit 或 redis: " + scenario);
        }
    }

    private void runRabbit() throws Exception {
        int total = intProperty("lt.messages", 100_000);
        int messageBytes = intProperty("lt.messageBytes", 256);
        int confirmBatch = intProperty("lt.confirmBatch", 256);
        int consumers = intProperty("lt.consumers", 4);
        int nackEvery = intProperty("lt.nackEvery", 0);
        int timeoutSeconds = intProperty("lt.timeoutSeconds", 120);
        boolean consumeAfterPublish = booleanProperty("lt.consumeAfterPublish", false);
        int postPublishDelaySeconds = intProperty("lt.postPublishDelaySeconds", 0);
        assertThat(total).isPositive();
        assertThat(messageBytes).isGreaterThanOrEqualTo(32);
        assertThat(confirmBatch).isPositive();
        assertThat(consumers).isPositive();

        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(property("lt.rabbit.host", "127.0.0.1"));
        factory.setPort(intProperty("lt.rabbit.port", 5672));
        factory.setUsername(property("lt.rabbit.user", "guest"));
        factory.setPassword(property("lt.rabbit.password", "guest"));
        factory.setAutomaticRecoveryEnabled(true);
        factory.setTopologyRecoveryEnabled(true);
        factory.setRequestedHeartbeat(10);
        factory.setConnectionTimeout(10_000);

        String suffix = UUID.randomUUID().toString();
        String exchange = "im.load.exchange." + suffix;
        String queue = "im.load.queue." + suffix;
        String routingKey = "load";
        AtomicIntegerArray seen = new AtomicIntegerArray(total);
        AtomicIntegerArray nacked = new AtomicIntegerArray(total);
        AtomicLongArray latencyMicros = new AtomicLongArray(total);
        AtomicLong deliveryAttempts = new AtomicLong();
        AtomicLong unique = new AtomicLong();
        AtomicLong duplicate = new AtomicLong();
        AtomicLong corrupt = new AtomicLong();
        AtomicLong redelivered = new AtomicLong();
        AtomicLong forcedNacks = new AtomicLong();
        CountDownLatch received = new CountDownLatch(total);
        List<Channel> consumerChannels = new ArrayList<>();
        long startedNanos = System.nanoTime();

        try (Connection connection = factory.newConnection("lucky-message-load-test");
             Channel publisher = connection.createChannel()) {
            publisher.exchangeDeclare(exchange, "direct", true, false, null);
            publisher.queueDeclare(queue, true, false, false, null);
            publisher.queueBind(queue, exchange, routingKey);

            Runnable startConsumers = () -> {
                try {
                    for (int i = 0; i < consumers; i++) {
                        Channel consumer = connection.createChannel();
                        consumer.basicQos(1_000);
                        consumerChannels.add(consumer);
                        DeliverCallback callback = (tag, delivery) -> {
                            deliveryAttempts.incrementAndGet();
                            if (delivery.getEnvelope().isRedeliver()) {
                                redelivered.incrementAndGet();
                            }
                            byte[] body = delivery.getBody();
                            int sequence = validateAndSequence(body);
                            if (sequence < 0 || sequence >= total) {
                                corrupt.incrementAndGet();
                                consumer.basicAck(delivery.getEnvelope().getDeliveryTag(), false);
                                return;
                            }
                            if (nackEvery > 0 && sequence % nackEvery == 0
                                    && nacked.compareAndSet(sequence, 0, 1)) {
                                forcedNacks.incrementAndGet();
                                consumer.basicNack(delivery.getEnvelope().getDeliveryTag(), false, true);
                                return;
                            }
                            if (seen.compareAndSet(sequence, 0, 1)) {
                                long sentNanos = ByteBuffer.wrap(body).getLong(8);
                                latencyMicros.set(sequence,
                                        Math.max(0L, (System.nanoTime() - sentNanos) / 1_000L));
                                unique.incrementAndGet();
                                received.countDown();
                            } else {
                                duplicate.incrementAndGet();
                            }
                            consumer.basicAck(delivery.getEnvelope().getDeliveryTag(), false);
                        };
                        consumer.basicConsume(queue, false, callback, tag -> { });
                    }
                } catch (Exception e) {
                    throw new IllegalStateException("启动 RabbitMQ 压测消费者失败", e);
                }
            };
            if (!consumeAfterPublish) {
                startConsumers.run();
            }

            publisher.confirmSelect();
            AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                    .deliveryMode(2)
                    .contentType("application/octet-stream")
                    .build();
            long publishStarted = System.nanoTime();
            for (int sequence = 0; sequence < total; sequence++) {
                byte[] body = payload(sequence, messageBytes, System.nanoTime());
                publisher.basicPublish(exchange, routingKey, true, properties, body);
                if ((sequence + 1) % confirmBatch == 0) {
                    publisher.waitForConfirmsOrDie(timeoutSeconds * 1_000L);
                }
            }
            publisher.waitForConfirmsOrDie(timeoutSeconds * 1_000L);
            long publishDone = System.nanoTime();
            if (consumeAfterPublish) {
                System.out.println("LOAD_PHASE=RABBIT_PUBLISHED_CONFIRMED");
                System.out.flush();
                if (postPublishDelaySeconds > 0) {
                    Thread.sleep(TimeUnit.SECONDS.toMillis(postPublishDelaySeconds));
                }
                long recoveryDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
                while (!connection.isOpen() && System.nanoTime() < recoveryDeadline) {
                    Thread.sleep(100L);
                }
                assertThat(connection.isOpen()).as("RabbitMQ 重启后连接应恢复").isTrue();
                startConsumers.run();
            }

            boolean completed = received.await(timeoutSeconds, TimeUnit.SECONDS);
            long doneNanos = System.nanoTime();
            long missing = received.getCount();
            long ready = publisher.messageCount(queue);
            Latency latency = latency(latencyMicros, total - (int) missing);
            double publishSeconds = seconds(publishDone - publishStarted);
            double endToEndSeconds = seconds(doneNanos - startedNanos);
            System.out.println("LOAD_RESULT_JSON={"
                    + "\"scenario\":\"rabbit\""
                    + ",\"messages\":" + total
                    + ",\"messageBytes\":" + messageBytes
                    + ",\"consumers\":" + consumers
                    + ",\"confirmBatch\":" + confirmBatch
                    + ",\"nackEvery\":" + nackEvery
                    + ",\"consumeAfterPublish\":" + consumeAfterPublish
                    + ",\"postPublishDelaySeconds\":" + postPublishDelaySeconds
                    + ",\"publishSeconds\":" + decimal(publishSeconds)
                    + ",\"endToEndSeconds\":" + decimal(endToEndSeconds)
                    + ",\"publishRate\":" + decimal(total / publishSeconds)
                    + ",\"endToEndRate\":" + decimal(total / endToEndSeconds)
                    + ",\"deliveryAttempts\":" + deliveryAttempts.get()
                    + ",\"unique\":" + unique.get()
                    + ",\"missing\":" + missing
                    + ",\"duplicates\":" + duplicate.get()
                    + ",\"forcedNacks\":" + forcedNacks.get()
                    + ",\"redelivered\":" + redelivered.get()
                    + ",\"corrupt\":" + corrupt.get()
                    + ",\"queueReady\":" + ready
                    + ",\"latencyMicrosP50\":" + latency.p50()
                    + ",\"latencyMicrosP95\":" + latency.p95()
                    + ",\"latencyMicrosP99\":" + latency.p99()
                    + ",\"latencyMicrosMax\":" + latency.max()
                    + "}");

            assertThat(completed).as("规定时间内应消费完全部消息").isTrue();
            assertThat(missing).as("消息丢失数").isZero();
            assertThat(corrupt.get()).as("CRC/序号损坏数").isZero();
            assertThat(unique.get()).isEqualTo(total);
            assertThat(ready).as("测试结束队列残留").isZero();
            if (nackEvery > 0) {
                assertThat(redelivered.get()).as("NACK 后重投数").isGreaterThanOrEqualTo(forcedNacks.get());
            }
        } finally {
            for (Channel channel : consumerChannels) {
                try {
                    if (channel.isOpen()) {
                        channel.close();
                    }
                } catch (Exception ignored) {
                    // 主断言优先，清理失败不覆盖压测结果。
                }
            }
            try (Connection cleanupConnection = factory.newConnection("lucky-message-load-cleanup");
                 Channel cleanup = cleanupConnection.createChannel()) {
                cleanup.queueDelete(queue);
                cleanup.exchangeDelete(exchange);
            }
        }
    }

    private void runRedis() throws Exception {
        int total = intProperty("lt.messages", 20_000);
        int users = intProperty("lt.users", 64);
        int concurrency = intProperty("lt.concurrency", 8);
        int pullBatch = intProperty("lt.pullBatch", 200);
        int payloadBytes = intProperty("lt.messageBytes", 256);
        assertThat(total).isPositive();
        assertThat(users).isBetween(1, total);
        assertThat(concurrency).isPositive();
        assertThat(pullBatch).isPositive();

        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(
                property("lt.redis.host", "127.0.0.1"), intProperty("lt.redis.port", 6379));
        String password = property("lt.redis.password", "");
        if (!password.isBlank()) {
            configuration.setPassword(RedisPassword.of(password));
        }
        LettuceConnectionFactory factory = new LettuceConnectionFactory(configuration);
        factory.afterPropertiesSet();
        factory.start();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        RedisOfflineMessageService service = new RedisOfflineMessageService(template);
        String runPrefix = "lt-" + UUID.randomUUID() + "-";
        ExecutorService pool = Executors.newFixedThreadPool(concurrency);
        AtomicLongArray storeLatencyMicros = new AtomicLongArray(total);
        AtomicLongArray ackLatencyMicros = new AtomicLongArray(total);
        AtomicInteger storeIndex = new AtomicInteger();
        AtomicInteger ackIndex = new AtomicInteger();
        AtomicLong corrupt = new AtomicLong();
        AtomicLong missing = new AtomicLong();
        AtomicLong residual = new AtomicLong();
        long startedNanos = System.nanoTime();

        try {
            List<Future<?>> stores = new ArrayList<>();
            for (int user = 0; user < users; user++) {
                final int userNo = user;
                final int count = messagesForUser(total, users, user);
                stores.add(pool.submit(() -> {
                    String userId = runPrefix + userNo;
                    for (int local = 0; local < count; local++) {
                        long messageId = messageId(userNo, local);
                        long t0 = System.nanoTime();
                        service.store(userId, OfflineMessageRecord.builder()
                                .messageId(messageId)
                                .messageType(1000)
                                .payload(redisPayload(userNo, local, payloadBytes))
                                .build());
                        storeLatencyMicros.set(storeIndex.getAndIncrement(), (System.nanoTime() - t0) / 1_000L);
                    }
                }));
            }
            await(stores);
            long storeDoneNanos = System.nanoTime();

            List<Future<?>> replays = new ArrayList<>();
            for (int user = 0; user < users; user++) {
                final int userNo = user;
                final int count = messagesForUser(total, users, user);
                replays.add(pool.submit(() -> {
                    String userId = runPrefix + userNo;
                    int expected = 0;
                    while (expected < count) {
                        List<OfflineMessageRecord> records = service.pull(userId, pullBatch);
                        if (records.isEmpty()) {
                            missing.addAndGet(count - expected);
                            break;
                        }
                        for (OfflineMessageRecord record : records) {
                            long expectedId = messageId(userNo, expected);
                            if (record.messageId() == null || record.messageId() != expectedId
                                    || !redisPayload(userNo, expected, payloadBytes).equals(record.payload())) {
                                corrupt.incrementAndGet();
                            }
                            long t0 = System.nanoTime();
                            service.acknowledgeDelivered(userId, Long.toString(expectedId));
                            ackLatencyMicros.set(ackIndex.getAndIncrement(), (System.nanoTime() - t0) / 1_000L);
                            expected++;
                        }
                    }
                    residual.addAndGet(service.pull(userId, 1).size());
                }));
            }
            await(replays);
            long doneNanos = System.nanoTime();

            Latency storeLatency = latency(storeLatencyMicros, storeIndex.get());
            Latency ackLatency = latency(ackLatencyMicros, ackIndex.get());
            double storeSeconds = seconds(storeDoneNanos - startedNanos);
            double endToEndSeconds = seconds(doneNanos - startedNanos);
            System.out.println("LOAD_RESULT_JSON={"
                    + "\"scenario\":\"redis\""
                    + ",\"messages\":" + total
                    + ",\"messageBytes\":" + payloadBytes
                    + ",\"users\":" + users
                    + ",\"concurrency\":" + concurrency
                    + ",\"pullBatch\":" + pullBatch
                    + ",\"storeSeconds\":" + decimal(storeSeconds)
                    + ",\"endToEndSeconds\":" + decimal(endToEndSeconds)
                    + ",\"storeRate\":" + decimal(total / storeSeconds)
                    + ",\"endToEndRate\":" + decimal(total / endToEndSeconds)
                    + ",\"stored\":" + storeIndex.get()
                    + ",\"acked\":" + ackIndex.get()
                    + ",\"missing\":" + missing.get()
                    + ",\"corruptOrOutOfOrder\":" + corrupt.get()
                    + ",\"residual\":" + residual.get()
                    + ",\"storeLatencyMicrosP50\":" + storeLatency.p50()
                    + ",\"storeLatencyMicrosP95\":" + storeLatency.p95()
                    + ",\"storeLatencyMicrosP99\":" + storeLatency.p99()
                    + ",\"storeLatencyMicrosMax\":" + storeLatency.max()
                    + ",\"ackLatencyMicrosP50\":" + ackLatency.p50()
                    + ",\"ackLatencyMicrosP95\":" + ackLatency.p95()
                    + ",\"ackLatencyMicrosP99\":" + ackLatency.p99()
                    + ",\"ackLatencyMicrosMax\":" + ackLatency.max()
                    + "}");

            assertThat(storeIndex.get()).isEqualTo(total);
            assertThat(ackIndex.get()).isEqualTo(total);
            assertThat(missing.get()).as("离线消息缺失数").isZero();
            assertThat(corrupt.get()).as("乱序或内容损坏数").isZero();
            assertThat(residual.get()).as("ACK 后残留用户数").isZero();
        } finally {
            pool.shutdownNow();
            for (int user = 0; user < users; user++) {
                template.delete("im:offline:message:" + runPrefix + user);
            }
            factory.destroy();
        }
    }

    private static byte[] payload(int sequence, int size, long sentNanos) {
        byte[] body = new byte[size];
        ByteBuffer buffer = ByteBuffer.wrap(body);
        buffer.putLong(sequence);
        buffer.putLong(sentNanos);
        for (int i = 16; i < size - Integer.BYTES; i++) {
            body[i] = (byte) (sequence * 31 + i);
        }
        CRC32 crc = new CRC32();
        crc.update(body, 0, size - Integer.BYTES);
        buffer.putInt(size - Integer.BYTES, (int) crc.getValue());
        return body;
    }

    private static int validateAndSequence(byte[] body) {
        if (body.length < 32) {
            return -1;
        }
        CRC32 crc = new CRC32();
        crc.update(body, 0, body.length - Integer.BYTES);
        int expected = ByteBuffer.wrap(body).getInt(body.length - Integer.BYTES);
        if ((int) crc.getValue() != expected) {
            return -1;
        }
        long sequence = ByteBuffer.wrap(body).getLong();
        return sequence > Integer.MAX_VALUE ? -1 : (int) sequence;
    }

    private static String redisPayload(int user, int local, int bytes) {
        String prefix = "{\"user\":" + user + ",\"sequence\":" + local + ",\"body\":\"";
        String suffix = "\"}";
        int padding = Math.max(0, bytes - prefix.getBytes(StandardCharsets.UTF_8).length - suffix.length());
        return prefix + "x".repeat(padding) + suffix;
    }

    private static int messagesForUser(int total, int users, int user) {
        return total / users + (user < total % users ? 1 : 0);
    }

    private static long messageId(int user, int local) {
        return (user + 1L) * 1_000_000_000L + local;
    }

    private static void await(List<Future<?>> futures) throws Exception {
        for (Future<?> future : futures) {
            future.get(10, TimeUnit.MINUTES);
        }
    }

    private static Latency latency(AtomicLongArray values, int count) {
        if (count <= 0) {
            return new Latency(0, 0, 0, 0);
        }
        long[] copy = new long[count];
        for (int i = 0; i < count; i++) {
            copy[i] = values.get(i);
        }
        Arrays.sort(copy);
        return new Latency(percentile(copy, 0.50), percentile(copy, 0.95),
                percentile(copy, 0.99), copy[copy.length - 1]);
    }

    private static long percentile(long[] sorted, double quantile) {
        int index = (int) Math.ceil(quantile * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
    }

    private static double seconds(long nanos) {
        return Math.max(0.000_001D, nanos / 1_000_000_000D);
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static int intProperty(String name, int fallback) {
        return Integer.parseInt(System.getProperty(name, Integer.toString(fallback)));
    }

    private static boolean booleanProperty(String name, boolean fallback) {
        return Boolean.parseBoolean(System.getProperty(name, Boolean.toString(fallback)));
    }

    private static String property(String name, String fallback) {
        return System.getProperty(name, fallback);
    }

    private record Latency(long p50, long p95, long p99, long max) { }
}
