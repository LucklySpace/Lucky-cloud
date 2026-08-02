package com.xy.lucky.logging.sender;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.logging.config.LoggingProperties;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPOutputStream;

/**
 * 异步日志批量发送器(业务侧,内置于每个服务)。
 *
 * <p><b>侵入小</b>:业务线程只经 logback 的 ASYNC 包装把事件交给本发送器的队列({@link #offer} 为 O(1)
 * 非阻塞、满即丢弃),序列化与网络全在独立发送线程,业务零阻塞。
 * <p><b>高吞吐</b>:发送线程<b>连续攒批</b>——按 {@code batchSize} 满 或 {@code flushIntervalMs} 到即发,
 * 一轮把队列尽量排空(不再是「每 flush 周期只发一批」的旧限速)。
 * <p><b>高可用/低消耗</b>:并发在途请求以 {@code maxInFlight} 信号量封顶——im-logging 慢时对<b>发送线程</b>
 * 回压(不是业务),队列随之填满、由 {@link #offer} 丢弃兜底,永不阻塞业务、永不无界堆积在途请求。
 */
@Slf4j
public class AsyncLogSender {

    private final LoggingProperties props;
    private final ObjectMapper objectMapper;
    private final BlockingQueue<Map<String, Object>> queue;
    private final HttpClient httpClient;
    private final Semaphore inFlight;
    private final String endpoint;
    private final AtomicLong dropped = new AtomicLong();

    private volatile boolean running = false;
    private Thread worker;

    public AsyncLogSender(LoggingProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.queue = new ArrayBlockingQueue<>(Math.max(256, props.getQueueCapacity()));
        // 显式 HTTP/1.1:默认 HTTP/2 对 cleartext 会走 h2c 升级握手(带 body 的 Upgrade 请求),
        // 服务端 http2.enabled 时 Reactor Netty 对此回 413→整批被拒(各模块日志发不出的真因)。内网日志投递用 1.1 足矣。
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
                .build();
        this.inFlight = new Semaphore(Math.max(1, props.getMaxInFlight()));
        this.endpoint = props.getServerBaseUrl().replaceAll("/+$", "") + props.getIngestBatchPath();
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        worker = new Thread(this::runLoop, "im-log-sender");
        worker.setDaemon(true);
        worker.start();
    }

    public void stop() {
        running = false;
        if (worker != null) {
            worker.interrupt();
        }
        drainRemaining();
    }

    /** 入队;满即丢弃(计数),绝不阻塞业务线程。 */
    public void offer(Map<String, Object> logRecord) {
        if (logRecord != null && !queue.offer(logRecord)) {
            dropped.incrementAndGet();
        }
    }

    public long getDropped() {
        return dropped.get();
    }

    private void runLoop() {
        final int batchSize = Math.max(1, props.getBatchSize());
        List<Map<String, Object>> batch = new ArrayList<>(batchSize);
        while (running) {
            try {
                Map<String, Object> first = queue.poll(props.getFlushIntervalMs(), TimeUnit.MILLISECONDS);
                if (first != null) {
                    batch.add(first);
                    queue.drainTo(batch, batchSize - 1);
                }
                if (!batch.isEmpty()) {
                    send(batch);
                    batch.clear();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                // 发送线程绝不因单次异常退出(否则整条外发停摆)
                batch.clear();
            }
        }
    }

    /** 小体压缩不划算的下限:低于此字节数不 gzip。 */
    private static final int GZIP_MIN_BYTES = 512;

    private void send(List<Map<String, Object>> batch) {
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(batch);
        } catch (Exception e) {
            log.debug("日志序列化失败,丢弃本批 size={}", batch.size());
            return;
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                .header("Content-Type", "application/json");
        if (props.getApiKey() != null && !props.getApiKey().isBlank()) {
            builder.header("X-Api-Key", props.getApiKey());
        }

        // 网络低消耗:开关开且批量体够大才压(小体压缩不划算);服务端 GzipRequestFilter 透明解压
        if (props.isGzipEnabled() && body.length >= GZIP_MIN_BYTES) {
            byte[] gz = gzip(body);
            if (gz != null && gz.length < body.length) {
                body = gz;
                builder.header("Content-Encoding", "gzip");
            }
        }

        try {
            inFlight.acquire(); // 回压点:只挡发送线程,不挡业务
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        boolean submitted = false;
        try {
            HttpRequest request = builder.POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((resp, err) -> inFlight.release());
            submitted = true;
        } catch (Exception e) {
            log.debug("日志外发提交失败", e);
        } finally {
            if (!submitted) {
                inFlight.release(); // 提交失败也要归还许可,避免许可泄漏
            }
        }
    }

    private byte[] gzip(byte[] raw) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(64, raw.length / 3));
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(raw);
        } catch (IOException e) {
            return null; // 压缩失败退回明文
        }
        return bos.toByteArray(); // gz 已 close→gzip 尾部写完,此处才是完整流
    }

    private void drainRemaining() {
        List<Map<String, Object>> batch = new ArrayList<>();
        queue.drainTo(batch);
        if (!batch.isEmpty()) {
            try {
                send(batch);
            } catch (Exception ignore) {
                // best-effort 停机排空
            }
        }
    }
}
