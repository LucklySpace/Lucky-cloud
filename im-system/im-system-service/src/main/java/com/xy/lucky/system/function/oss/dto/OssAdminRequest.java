package com.xy.lucky.system.function.oss.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class OssAdminRequest {

    private OssAdminRequest() {
    }

    @Schema(description = "批量删除 OSS 元数据请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotBlank String> ids
    ) {
    }
}
