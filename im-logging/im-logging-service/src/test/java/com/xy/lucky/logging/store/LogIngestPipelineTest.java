package com.xy.lucky.logging.store;

import com.xy.lucky.logging.config.LoggingServiceProperties;
import com.xy.lucky.logging.service.LogAnalysisService;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 高吞吐批量管道:入队的日志被工作线程攒批批量落库 + 逐条聚合;未启动时 offer 安全返回 false。
 */
class LogIngestPipelineTest {

    /** 收集批量落库的假存储。 */
    static final class CollectingStore implements LogStore {
        final List<LogRecordVo> saved = Collections.synchronizedList(new ArrayList<>());

        @Override public String name() { return "test"; }
        @Override public void saveBatch(List<LogRecordVo> records) { saved.addAll(records); }
        @Override public Page<LogRecordVo> query(LogQuery q) { return Page.empty(); }
        @Override public Map<String, Long> histogram(LogQuery q, String interval) { return Map.of(); }
        @Override public List<Map<String, Object>> top(String d, LocalDateTime s, LocalDateTime e, int l) { return List.of(); }
        @Override public long deleteBefore(LocalDateTime cutoff) { return 0; }
        @Override public long deleteModuleBefore(String module, LocalDateTime cutoff) { return 0; }
        @Override public long deleteByIds(List<String> ids) { return 0; }
    }

    private LogRecordVo record(int i) {
        return LogRecordVo.builder().level(LogLevel.INFO).module("m").service("s").message("msg-" + i).build();
    }

    @Test
    void batchesOfferedRecordsToStoreAndAggregates() throws InterruptedException {
        LoggingServiceProperties props = new LoggingServiceProperties();
        props.getPipeline().setRingBufferSize(1024);
        props.getPipeline().setThreadCount(1);
        props.getPipeline().setBatchSize(4);
        props.getPipeline().setFlushIntervalMs(30);

        CollectingStore store = new CollectingStore();
        LogAnalysisService analysis = mock(LogAnalysisService.class);
        LogIngestPipeline pipeline = new LogIngestPipeline(props, store, analysis);
        pipeline.start();
        try {
            for (int i = 0; i < 10; i++) {
                assertThat(pipeline.offer(record(i))).isTrue();
            }
            long deadline = System.currentTimeMillis() + 3000;
            while (store.saved.size() < 10 && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            assertThat(store.saved).hasSize(10);
            verify(analysis, atLeastOnce()).aggregate(any());
        } finally {
            pipeline.stop();
        }
    }

    @Test
    void offerBeforeStartReturnsFalseSafely() {
        LoggingServiceProperties props = new LoggingServiceProperties();
        LogIngestPipeline pipeline = new LogIngestPipeline(props, new CollectingStore(), mock(LogAnalysisService.class));
        // 未 start():缓冲未建,offer 不得抛异常、返回 false(交由直写兜底)
        assertThat(pipeline.offer(record(0))).isFalse();
    }
}
