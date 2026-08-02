package com.xy.lucky.logging.store;

import com.xy.lucky.rpc.api.logging.vo.LogRecordVo;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 日志存储后端 SPI —— 「平替 ELK · 多数据源」的接缝。
 *
 * <p>采集(批量写)与查询(检索/直方图/TopN/清理)全部经此抽象,与具体存储解耦:默认
 * {@code PostgresLogStore},高吞吐场景插 {@code ClickHouseLogStore},将来接 ES/Loki 只加实现、
 * 不动采集与查询上层。运行时由 {@code lucky.im.logging.store} 选择激活哪一个(单一激活 Bean)。
 */
public interface LogStore {

    /** 后端标识(postgres/clickhouse/...),用于诊断与 /meta。 */
    String name();

    /** 批量落库(管道攒批后调用)。实现须自行吞掉异常或抛出由上层兜底,绝不能反噬采集线程。 */
    void saveBatch(List<LogRecordVo> records);

    /** 分页检索(按 traceId/module/service/env/level/keyword + 时间范围,时间倒序)。 */
    Page<LogRecordVo> query(LogQuery query);

    /** 时间直方图:桶(按 interval=hour/minute)→ 条数。 */
    Map<String, Long> histogram(LogQuery query, String interval);

    /** TopN 聚合。dimension:{@code services} | {@code addresses} | {@code errors}。 */
    List<Map<String, Object>> top(String dimension, LocalDateTime start, LocalDateTime end, int limit);

    /** 删除 cutoff 之前的日志,返回删除条数(用于保留期清理)。 */
    long deleteBefore(LocalDateTime cutoff);

    /** 删除某模块 cutoff 之前的日志,返回删除条数。 */
    long deleteModuleBefore(String module, LocalDateTime cutoff);

    /** 按日志 ID 批量删除,返回删除条数。 */
    long deleteByIds(List<String> ids);
}
