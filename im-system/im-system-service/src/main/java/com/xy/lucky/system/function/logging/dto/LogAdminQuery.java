package com.xy.lucky.system.function.logging.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.xy.lucky.rpc.api.logging.enums.LogLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台日志检索请求，承接 admin 表格的 pageNum/pageSize 分页契约。
 */
@Data
@Schema(description = "日志检索查询")
public class LogAdminQuery {

    @Schema(description = "模块名")
    private String module;

    @Schema(description = "服务名")
    private String service;

    @Schema(description = "环境")
    private String env;

    @Schema(description = "级别：TRACE/DEBUG/INFO/WARN/ERROR")
    private LogLevel level;

    @Schema(description = "链路 ID，传入后按链路钻取")
    private String traceId;

    @Schema(description = "关键字，匹配日志内容")
    private String keyword;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Schema(description = "开始时间", example = "2026-07-31 00:00:00")
    private LocalDateTime start;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Schema(description = "结束时间", example = "2026-07-31 23:59:59")
    private LocalDateTime end;

    @Min(1)
    @Schema(description = "页码，从 1 开始")
    private Integer pageNum = 1;

    @Min(1)
    @Max(500)
    @Schema(description = "每页条数")
    private Integer pageSize = 20;

    public int safePageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public int safePageSize() {
        int size = pageSize == null || pageSize < 1 ? 20 : pageSize;
        return Math.min(size, 500);
    }
}
