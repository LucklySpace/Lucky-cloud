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
import lombok.extern.slf4j.Slf4j;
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

@Slf4j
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
        log.debug("分页查询敏感词: event=system.sensitive-word action=list-word status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return sensitiveWordAdminConvert.toWordPage(sensitiveWordAdminService.pageWords(query));
    }

    @PutMapping("/words")
    @Operation(summary = "创建或更新敏感词")
    public Boolean saveWord(@Valid @RequestBody SensitiveWordAdminRequest.SaveWord request) {
        log.info("创建或更新敏感词: event=system.sensitive-word action=save-word status=received id={} typeId={} wordStatus={}", request.id(), request.typeId(), request.status());
        return sensitiveWordAdminService.saveWord(sensitiveWordAdminConvert.toPo(request));
    }

    @DeleteMapping("/words/{id}")
    @Operation(summary = "删除敏感词")
    public Boolean deleteWord(@PathVariable @NotNull Long id) {
        log.info("删除敏感词: event=system.sensitive-word action=delete-word status=received id={}", id);
        return sensitiveWordAdminService.deleteWord(id);
    }

    @PostMapping("/words/import")
    @Operation(summary = "批量导入敏感词字典")
    public Integer importWords(@Valid @RequestBody SensitiveWordImportRequest request) {
        log.info("批量导入敏感词字典: event=system.sensitive-word action=import-word status=received typeId={} count={}", request.typeId(), request.words() == null ? 0 : request.words().size());
        return sensitiveWordAdminService.importWords(request);
    }

    @PostMapping("/types/page")
    @Operation(summary = "分页查询敏感词分类")
    public Page<SensitiveWordAdminVo.Type> pageTypes(@Valid @RequestBody SensitiveWordTypeQuery query) {
        log.debug("分页查询敏感词分类: event=system.sensitive-word action=list-type status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return sensitiveWordAdminConvert.toTypePage(sensitiveWordAdminService.pageTypes(query));
    }

    @PutMapping("/types")
    @Operation(summary = "创建或更新敏感词分类")
    public Boolean saveType(@Valid @RequestBody SensitiveWordAdminRequest.SaveType request) {
        log.info("创建或更新敏感词分类: event=system.sensitive-word action=save-type status=received id={} typeCode={}", request.id(), request.typeCode());
        return sensitiveWordAdminService.saveType(sensitiveWordAdminConvert.toPo(request));
    }

    @DeleteMapping("/types/{id}")
    @Operation(summary = "删除敏感词分类")
    public Boolean deleteType(@PathVariable @NotNull Long id) {
        log.info("删除敏感词分类: event=system.sensitive-word action=delete-type status=received id={}", id);
        return sensitiveWordAdminService.deleteType(id);
    }

    @GetMapping("/audit/recent")
    @Operation(summary = "查询最近敏感词命中审计留痕")
    public List<SensitiveHitAuditReader.SensitiveHitAuditVo> recentAudit(
            @RequestParam(name = "limit", defaultValue = "100") int limit) {
        log.debug("查询最近敏感词命中审计: event=system.sensitive-word action=recent-audit status=received limit={}", limit);
        return sensitiveHitAuditReader.recent(limit);
    }
}
