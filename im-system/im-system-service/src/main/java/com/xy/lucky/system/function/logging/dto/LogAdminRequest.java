package com.xy.lucky.system.function.logging.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class LogAdminRequest {

    private LogAdminRequest() {
    }

    @Schema(description = "日志批量删除请求")
    public record BatchDelete(
            @NotEmpty
            @Schema(description = "日志 ID 列表")
            List<String> ids
    ) {
    }

    @Schema(description = "日志保留期清理请求")
    public record Cleanup(
            @Schema(description = "模块名；为空表示清理所有模块")
            String module,

            @NotNull
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
            @Schema(description = "清理该时间之前的日志", example = "2026-07-01 00:00:00")
            LocalDateTime cutoff,

            @Schema(description = "是否确认执行；清理属于高风险操作，必须显式传 true")
            Boolean confirmed
    ) {
        public boolean isConfirmed() {
            return Boolean.TRUE.equals(confirmed);
        }
    }
}
