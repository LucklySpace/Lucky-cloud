package com.xy.lucky.system.function.content.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.content.convert.SensitiveWordAdminConvert;
import com.xy.lucky.system.function.content.dto.SensitiveWordAdminRequest;
import com.xy.lucky.system.function.content.dto.SensitiveWordAdminVo;
import com.xy.lucky.system.function.content.dto.SensitiveWordImportRequest;
import com.xy.lucky.system.function.content.dto.SensitiveWordQuery;
import com.xy.lucky.system.function.content.dto.SensitiveWordTypeQuery;
import com.xy.lucky.system.function.content.service.SensitiveHitAuditReader;
import com.xy.lucky.system.function.content.service.SensitiveWordAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/sensitive-words")
@Tag(name = "ImSensitiveWordAdmin", description = "敏感词与敏感词分类后台管理")
@RequirePermission("im:sensitive")
public class SensitiveWordAdminController {

    private final SensitiveWordAdminService sensitiveWordAdminService;
    private final SensitiveWordAdminConvert sensitiveWordAdminConvert;
    private final SensitiveHitAuditReader sensitiveHitAuditReader;

    @PostMapping("/words/page")
    @Operation(summary = "分页查询敏感词")
    public Page<SensitiveWordAdminVo.Word> pageWords(@Valid @RequestBody SensitiveWordQuery query) {
        return sensitiveWordAdminConvert.toWordPage(sensitiveWordAdminService.pageWords(query));
    }

    @PutMapping("/words")
    @Operation(summary = "创建或更新敏感词")
    public Boolean saveWord(@Valid @RequestBody SensitiveWordAdminRequest.SaveWord request) {
        return sensitiveWordAdminService.saveWord(sensitiveWordAdminConvert.toPo(request));
    }

    @DeleteMapping("/words/{id}")
    @Operation(summary = "删除敏感词")
    public Boolean deleteWord(@PathVariable @NotNull Long id) {
        return sensitiveWordAdminService.deleteWord(id);
    }

    @PostMapping("/words/import")
    @Operation(summary = "批量导入敏感词字典")
    public Integer importWords(@Valid @RequestBody SensitiveWordImportRequest request) {
        return sensitiveWordAdminService.importWords(request);
    }

    @PostMapping("/types/page")
    @Operation(summary = "分页查询敏感词分类")
    public Page<SensitiveWordAdminVo.Type> pageTypes(@Valid @RequestBody SensitiveWordTypeQuery query) {
        return sensitiveWordAdminConvert.toTypePage(sensitiveWordAdminService.pageTypes(query));
    }

    @PutMapping("/types")
    @Operation(summary = "创建或更新敏感词分类")
    public Boolean saveType(@Valid @RequestBody SensitiveWordAdminRequest.SaveType request) {
        return sensitiveWordAdminService.saveType(sensitiveWordAdminConvert.toPo(request));
    }

    @DeleteMapping("/types/{id}")
    @Operation(summary = "删除敏感词分类")
    public Boolean deleteType(@PathVariable @NotNull Long id) {
        return sensitiveWordAdminService.deleteType(id);
    }

    @GetMapping("/audit/recent")
    @Operation(summary = "查询最近敏感词命中审计留痕")
    public List<SensitiveHitAuditReader.SensitiveHitAuditVo> recentAudit(
            @RequestParam(name = "limit", defaultValue = "100") int limit) {
        return sensitiveHitAuditReader.recent(limit);
    }
}
