package com.xy.lucky.system.function.i18n.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.i18n.convert.I18nAdminConvert;
import com.xy.lucky.system.function.i18n.dto.I18nAdminRequest;
import com.xy.lucky.system.function.i18n.dto.I18nAdminVo;
import com.xy.lucky.system.function.i18n.dto.I18nQuery;
import com.xy.lucky.system.function.i18n.service.I18nAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/i18n")
@Tag(name = "I18nAdmin", description = "国际化语言、命名空间、翻译项与发布包管理")
public class I18nAdminController {
    private final I18nAdminService i18nAdminService;
    private final I18nAdminConvert i18nAdminConvert;

    @PostMapping("/languages/page")
    @Operation(summary = "分页查询语言")
    @RequirePermission("im:i18n")
    public Page<I18nAdminVo.Language> pageLanguages(@Valid @RequestBody I18nQuery.Language query) {
        log.debug("分页查询语言: event=system.i18n action=list-language status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return i18nAdminConvert.toLanguagePage(i18nAdminService.pageLanguages(query));
    }

    @GetMapping("/languages/options")
    @Operation(summary = "语言下拉选项")
    @RequirePermission("im:i18n")
    public List<LookupOption> languageOptions(@RequestParam(required = false) String keyword) {
        log.debug("查询语言下拉选项: event=system.i18n action=language-options status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return i18nAdminService.languageOptions(keyword);
    }

    @PutMapping("/languages")
    @Operation(summary = "保存语言")
    @RequirePermission("im:i18n")
    public Boolean saveLanguage(@Valid @RequestBody I18nAdminRequest.SaveLanguage request) {
        log.info("保存语言: event=system.i18n action=save-language status=received id={} localeCode={}", request.id(), request.localeCode());
        return i18nAdminService.saveLanguage(i18nAdminConvert.toPo(request));
    }

    @PutMapping("/languages/status")
    @Operation(summary = "更新语言状态")
    @RequirePermission("im:i18n")
    public Boolean updateLanguageStatus(@Valid @RequestBody I18nAdminRequest.Status request) {
        log.info("更新语言状态: event=system.i18n action=update-language-status status=received id={} languageStatus={}", request.id(), request.status());
        return i18nAdminService.updateLanguageStatus(request);
    }

    @PostMapping("/namespaces/page")
    @Operation(summary = "分页查询命名空间")
    @RequirePermission("im:i18n")
    public Page<I18nAdminVo.Namespace> pageNamespaces(@Valid @RequestBody I18nQuery.Namespace query) {
        log.debug("分页查询命名空间: event=system.i18n action=list-namespace status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return i18nAdminConvert.toNamespacePage(i18nAdminService.pageNamespaces(query));
    }

    @GetMapping("/namespaces/options")
    @Operation(summary = "命名空间下拉选项")
    @RequirePermission("im:i18n")
    public List<LookupOption> namespaceOptions(@RequestParam(required = false) String keyword) {
        log.debug("查询命名空间下拉选项: event=system.i18n action=namespace-options status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return i18nAdminService.namespaceOptions(keyword);
    }

    @PutMapping("/namespaces")
    @Operation(summary = "保存命名空间")
    @RequirePermission("im:i18n")
    public Boolean saveNamespace(@Valid @RequestBody I18nAdminRequest.SaveNamespace request) {
        log.info("保存命名空间: event=system.i18n action=save-namespace status=received id={} namespaceCode={}", request.id(), request.namespaceCode());
        return i18nAdminService.saveNamespace(i18nAdminConvert.toPo(request));
    }

    @PutMapping("/namespaces/status")
    @Operation(summary = "更新命名空间状态")
    @RequirePermission("im:i18n")
    public Boolean updateNamespaceStatus(@Valid @RequestBody I18nAdminRequest.Status request) {
        log.info("更新命名空间状态: event=system.i18n action=update-namespace-status status=received id={} namespaceStatus={}", request.id(), request.status());
        return i18nAdminService.updateNamespaceStatus(request);
    }

    @PostMapping("/messages/page")
    @Operation(summary = "分页查询翻译项")
    @RequirePermission("im:i18n")
    public Page<I18nAdminVo.Message> pageMessages(@Valid @RequestBody I18nQuery.Message query) {
        log.debug("分页查询翻译项: event=system.i18n action=list-message status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return i18nAdminConvert.toMessagePage(i18nAdminService.pageMessages(query));
    }

    @PutMapping("/messages")
    @Operation(summary = "保存翻译项")
    @RequirePermission("im:i18n")
    public Boolean saveMessage(@Valid @RequestBody I18nAdminRequest.SaveMessage request) {
        log.info("保存翻译项: event=system.i18n action=save-message status=received id={} namespaceId={} localeCode={}", request.id(), request.namespaceId(), request.localeCode());
        return i18nAdminService.saveMessage(i18nAdminConvert.toPo(request));
    }

    @PutMapping("/messages/review")
    @Operation(summary = "审核翻译项")
    @RequirePermission("im:i18n")
    public Boolean reviewMessage(@Valid @RequestBody I18nAdminRequest.Review request) {
        log.info("审核翻译项: event=system.i18n action=review-message status=received id={} reviewStatus={}", request.id(), request.reviewStatus());
        return i18nAdminService.reviewMessage(request);
    }

    @DeleteMapping("/messages/{id}")
    @Operation(summary = "删除翻译项")
    @RequirePermission("im:i18n")
    public Boolean deleteMessage(@PathVariable @NotNull Long id) {
        log.info("删除翻译项: event=system.i18n action=delete-message status=received id={}", id);
        return i18nAdminService.deleteMessage(id);
    }

    @PostMapping("/messages/batch-delete")
    @Operation(summary = "批量删除翻译项")
    @RequirePermission("im:i18n")
    public Boolean batchDeleteMessages(@Valid @RequestBody I18nAdminRequest.BatchDeleteMessages request) {
        log.info("批量删除翻译项: event=system.i18n action=delete-message status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return i18nAdminService.deleteMessages(request.ids());
    }

    @PutMapping("/messages/import")
    @Operation(summary = "批量导入翻译项")
    @RequirePermission("im:i18n")
    public Integer bulkUpsertMessages(@Valid @RequestBody I18nAdminRequest.BulkUpsertMessages request) {
        log.info("批量导入翻译项: event=system.i18n action=import-message status=received namespaceId={} localeCode={} count={}", request.namespaceId(), request.localeCode(), request.messages() == null ? 0 : request.messages().size());
        return i18nAdminService.bulkUpsertMessages(request);
    }

    @GetMapping("/messages/export")
    @Operation(summary = "导出翻译 Map")
    @RequirePermission("im:i18n")
    public Map<String, String> exportMessages(
            @RequestParam @NotNull Long namespaceId,
            @RequestParam @NotBlank String localeCode
    ) {
        log.debug("导出翻译 Map: event=system.i18n action=export-message status=received namespaceId={} localeCode={}", namespaceId, localeCode);
        return i18nAdminService.exportMessages(namespaceId, localeCode);
    }

    @PostMapping("/bundles/page")
    @Operation(summary = "分页查询发布语言包")
    @RequirePermission("im:i18n")
    public Page<I18nAdminVo.Bundle> pageBundles(@Valid @RequestBody I18nQuery.Bundle query) {
        log.debug("分页查询发布语言包: event=system.i18n action=list-bundle status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return i18nAdminConvert.toBundlePage(i18nAdminService.pageBundles(query));
    }

    @PutMapping("/bundles/publish")
    @Operation(summary = "发布语言包")
    @RequirePermission("im:i18n")
    public I18nAdminVo.Bundle publishBundle(@Valid @RequestBody I18nAdminRequest.PublishBundle request) {
        log.info("发布语言包: event=system.i18n action=publish-bundle status=received namespaceId={} localeCode={}", request.namespaceId(), request.localeCode());
        return i18nAdminConvert.toVo(i18nAdminService.publishBundle(request));
    }

    @GetMapping("/public/{namespaceCode}/{localeCode}")
    @Operation(summary = "获取客户端发布语言包")
    public I18nAdminVo.PublicBundle publicBundle(
            @PathVariable @NotBlank String namespaceCode,
            @PathVariable @NotBlank String localeCode
    ) {
        log.debug("获取客户端发布语言包: event=system.i18n action=public-bundle status=received namespaceCode={} localeCode={}", namespaceCode, localeCode);
        return i18nAdminService.publicBundle(namespaceCode, localeCode);
    }
}
