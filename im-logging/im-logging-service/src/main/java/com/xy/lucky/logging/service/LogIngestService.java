package com.xy.lucky.logging.service;

import com.xy.lucky.logging.store.LogIngestPipeline;
import com.xy.lucky.logging.store.LogStore;
import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Sinks;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 日志摄取入口。
 *
 * <p>三件事:①实时 tail(即时 emit 到 sink,供 WebSocket 直播,廉价非阻塞)；②批量落库(入
 * {@link LogIngestPipeline} 攒批,存储与入口解耦——高吞吐、低消耗、不反噬采集)；③管道关闭或过载
 * 丢弃时,直写 {@link LogStore} 兜底。入库/聚合失败一律吞掉,绝不把日志管道的问题传导回业务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogIngestService {

    private final LogStore logStore;
    private final LogIngestPipeline pipeline;
    private final LogAnalysisService analysisService;
    private final Sinks.Many<LogRecordVo> logSink;

    /** 单条摄取。 */
    public void ingest(LogRecordVo record) {
        prepare(record);
        logSink.tryEmitNext(record);
        if (!pipeline.isEnabled() || !pipeline.offer(record)) {
            directWrite(List.of(record));
        }
    }

    /** 批量摄取(采集端 AsyncLogSender 的主路径)。 */
    public void ingestBatch(List<LogRecordVo> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<LogRecordVo> overflow = null;
        for (LogRecordVo r : records) {
            prepare(r);
            logSink.tryEmitNext(r);
            if (!pipeline.isEnabled() || !pipeline.offer(r)) {
                if (overflow == null) {
                    overflow = new ArrayList<>();
                }
                overflow.add(r);
            }
        }
        if (overflow != null) {
            directWrite(overflow);
        }
    }

    /** 直写兜底(管道关闭或过载):批量落库 + 逐条聚合,失败只记日志。 */
    private void directWrite(List<LogRecordVo> batch) {
        try {
            logStore.saveBatch(batch);
        } catch (Exception e) {
            log.error("日志直写落库失败: event=logging.ingest action=direct-write status=failed batchSize={}",
                    batch.size(), e);
        }
        for (LogRecordVo r : batch) {
            try {
                analysisService.aggregate(r);
            } catch (Exception e) {
                // 聚合旁路,失败不影响
                log.debug("日志聚合旁路失败: event=logging.ingest action=aggregate status=degraded logId={} reason={}",
                        r.getId(), e.getMessage());
            }
        }
    }

    private void prepare(LogRecordVo record) {
        if (record.getId() == null) {
            record.setId(UUID.randomUUID().toString());
        }
        if (record.getTimestamp() == null) {
            record.setTimestamp(LocalDateTime.now());
        }
    }
}
