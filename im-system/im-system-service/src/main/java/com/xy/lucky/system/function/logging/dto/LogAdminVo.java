package com.xy.lucky.system.function.logging.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class LogAdminVo {

    private LogAdminVo() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "日志记录")
    public record Log(
            @Schema(description = "日志 ID")
            String id,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "日志时间")
            LocalDateTime timestamp,
            @Schema(description = "级别")
            LogLevel level,
            @Schema(description = "模块")
            String module,
            @Schema(description = "服务")
            String service,
            @Schema(description = "实例地址（已脱敏）")
            String address,
            @Schema(description = "环境")
            String env,
            @Schema(description = "traceId")
            String traceId,
            @Schema(description = "spanId")
            String spanId,
            @Schema(description = "requestId")
            String requestId,
            @Schema(description = "用户 ID")
            String userId,
            @Schema(description = "日志器")
            String logger,
            @Schema(description = "线程")
            String thread,
            @Schema(description = "日志内容")
            String message,
            @Schema(description = "异常摘要")
            String exception
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "日志详情")
    public record LogDetail(
            @Schema(description = "日志 ID")
            String id,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "日志时间")
            LocalDateTime timestamp,
            @Schema(description = "级别")
            LogLevel level,
            @Schema(description = "模块")
            String module,
            @Schema(description = "服务")
            String service,
            @Schema(description = "实例地址")
            String address,
            @Schema(description = "环境")
            String env,
            @Schema(description = "traceId")
            String traceId,
            @Schema(description = "spanId")
            String spanId,
            @Schema(description = "requestId")
            String requestId,
            @Schema(description = "用户 ID")
            String userId,
            @Schema(description = "日志器")
            String logger,
            @Schema(description = "线程")
            String thread,
            @Schema(description = "日志内容")
            String message,
            @Schema(description = "异常堆栈")
            String exception,
            @Schema(description = "标签")
            String tags,
            @Schema(description = "上下文")
            String context
    ) {
    }

    @Schema(description = "日志分页结果")
    public record PageResult(
            List<Log> list,
            long total,
            int pageNum,
            int pageSize
    ) {
    }

    @Schema(description = "日志统计概览")
    public record Overview(
            long total,
            long error,
            long warn,
            long services,
            double errorRate,
            Map<String, Long> levels,
            List<Bucket> trend,
            List<TopItem> topServices,
            List<TopItem> topAddresses,
            List<TopItem> topErrors
    ) {
    }

    @Schema(description = "时间桶统计")
    public record Bucket(
            @Schema(description = "时间桶")
            String bucket,
            @Schema(description = "数量")
            long count
    ) {
    }

    @Schema(description = "TopN 统计项")
    public record TopItem(
            @Schema(description = "名称")
            String name,
            @Schema(description = "数量")
            long count
    ) {
    }

    @Schema(description = "链路追踪视图")
    public record TraceView(
            @Schema(description = "traceId")
            String traceId,
            @Schema(description = "日志总数")
            long total,
            @Schema(description = "错误日志数")
            long errors,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "开始时间")
            LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "结束时间")
            LocalDateTime endTime,
            @Schema(description = "链路持续时间毫秒")
            long durationMs,
            @Schema(description = "Span/服务节点")
            List<TraceSpan> spans,
            @Schema(description = "链路日志")
            List<TraceLog> logs
    ) {
    }

    @Schema(description = "链路 Span/服务节点")
    public record TraceSpan(
            @Schema(description = "Span ID")
            String spanId,
            @Schema(description = "服务")
            String service,
            @Schema(description = "模块")
            String module,
            @Schema(description = "日志器")
            String logger,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "开始时间")
            LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "结束时间")
            LocalDateTime endTime,
            @Schema(description = "持续时间毫秒")
            long durationMs,
            @Schema(description = "日志条数")
            long logs,
            @Schema(description = "是否包含错误")
            boolean error
    ) {
    }

    @Schema(description = "链路日志项")
    public record TraceLog(
            @Schema(description = "日志 ID")
            String id,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "日志时间")
            LocalDateTime timestamp,
            @Schema(description = "级别")
            LogLevel level,
            @Schema(description = "服务")
            String service,
            @Schema(description = "模块")
            String module,
            @Schema(description = "Span ID")
            String spanId,
            @Schema(description = "日志内容")
            String message,
            @Schema(description = "异常摘要")
            String exception
    ) {
    }

    @Schema(description = "日志清理结果")
    public record CleanupResult(
            @Schema(description = "删除条数；ClickHouse 异步 mutation 返回 0")
            long deleted,
            @Schema(description = "提示")
            String message
    ) {
    }
}
