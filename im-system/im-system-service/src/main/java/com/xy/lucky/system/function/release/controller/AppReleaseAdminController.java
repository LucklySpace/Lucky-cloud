package com.xy.lucky.system.function.release.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.release.convert.AppReleaseConvert;
import com.xy.lucky.system.function.release.dto.AppQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseAssetQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseRequest;
import com.xy.lucky.system.function.release.dto.AppReleaseVo;
import com.xy.lucky.system.function.release.service.AppReleaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/releases")
@Tag(name = "AppReleaseAdmin", description = "应用发布、安装包上传、灰度与多端更新管理")
public class AppReleaseAdminController {
    private final AppReleaseService appReleaseService;
    private final AppReleaseConvert appReleaseConvert;

    @PostMapping("/apps/page")
    @Operation(summary = "分页查询应用")
    @RequirePermission("im:release")
    public Page<AppReleaseVo.App> pageApps(@Valid @RequestBody AppQuery query) {
        log.debug("分页查询应用: event=system.release action=list-app status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return appReleaseConvert.toAppPage(appReleaseService.pageApps(query));
    }

    @GetMapping("/apps/options")
    @Operation(summary = "查询应用下拉选项")
    @RequirePermission("im:release")
    public List<LookupOption> appOptions(@RequestParam(required = false) String keyword) {
        log.debug("查询应用下拉选项: event=system.release action=app-options status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return appReleaseService.appOptions(keyword);
    }

    @GetMapping("/apps/{id}")
    @Operation(summary = "查询应用详情")
    @RequirePermission("im:release")
    public AppReleaseVo.App getApp(@PathVariable @NotNull Long id) {
        log.debug("查询应用详情: event=system.release action=query-app status=received id={}", id);
        return appReleaseConvert.toVo(appReleaseService.getApp(id));
    }

    @PutMapping("/apps")
    @Operation(summary = "保存应用")
    @RequirePermission("im:release")
    public Boolean saveApp(@Valid @RequestBody AppReleaseRequest.SaveApp request) {
        log.info("保存应用: event=system.release action=save-app status=received id={} appCode={}", request.id(), request.appCode());
        return appReleaseService.saveApp(appReleaseConvert.toPo(request));
    }

    @PostMapping("/versions/page")
    @Operation(summary = "分页查询发布版本")
    @RequirePermission("im:release")
    public Page<AppReleaseVo.Release> pageReleases(@Valid @RequestBody AppReleaseQuery query) {
        log.debug("分页查询发布版本: event=system.release action=list-release status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return appReleaseConvert.toReleasePage(appReleaseService.pageReleases(query));
    }

    @GetMapping("/versions/{id}")
    @Operation(summary = "查询发布版本详情")
    @RequirePermission("im:release")
    public AppReleaseVo.Release getRelease(@PathVariable @NotNull Long id) {
        log.debug("查询发布版本详情: event=system.release action=query-release status=received id={}", id);
        return appReleaseConvert.toVo(appReleaseService.getRelease(id));
    }

    @PutMapping("/versions")
    @Operation(summary = "保存发布版本")
    @RequirePermission("im:release")
    public Boolean saveRelease(@Valid @RequestBody AppReleaseRequest.SaveRelease request) {
        log.info("保存发布版本: event=system.release action=save-release status=received id={} appId={} channel={}", request.id(), request.appId(), request.channel());
        return appReleaseService.saveRelease(appReleaseConvert.toPo(request));
    }

    @PutMapping("/versions/status")
    @Operation(summary = "更新发布状态")
    @RequirePermission("im:release")
    public Boolean updateReleaseStatus(@Valid @RequestBody AppReleaseRequest.ReleaseStatus request) {
        log.info("更新发布状态: event=system.release action=update-release-status status=received id={} releaseStatus={}", request.id(), request.status());
        return appReleaseService.updateReleaseStatus(request);
    }

    @PostMapping("/assets/page")
    @Operation(summary = "分页查询安装包资产")
    @RequirePermission("im:release")
    public Page<AppReleaseVo.Asset> pageAssets(@Valid @RequestBody AppReleaseAssetQuery query) {
        log.debug("分页查询安装包资产: event=system.release action=list-asset status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return appReleaseConvert.toAssetPage(appReleaseService.pageAssets(query));
    }

    @GetMapping("/assets/{id}")
    @Operation(summary = "查询安装包资产详情")
    @RequirePermission("im:release")
    public AppReleaseVo.Asset getAsset(@PathVariable @NotNull Long id) {
        log.debug("查询安装包资产详情: event=system.release action=query-asset status=received id={}", id);
        return appReleaseConvert.toVo(appReleaseService.getAsset(id));
    }

    @PutMapping("/assets")
    @Operation(summary = "保存安装包资产元数据")
    @RequirePermission("im:release")
    public Boolean saveAsset(@Valid @RequestBody AppReleaseRequest.SaveAsset request) {
        log.info("保存安装包资产元数据: event=system.release action=save-asset status=received id={} appId={} releaseId={}", request.id(), request.appId(), request.releaseId());
        return appReleaseService.saveAsset(appReleaseConvert.toPo(request));
    }

    @PostMapping("/assets/upload")
    @Operation(summary = "上传发布资产")
    @RequirePermission("im:release")
    public AppReleaseVo.Asset uploadAsset(
            @RequestParam @NotNull Long appId,
            @RequestParam @NotNull Long releaseId,
            @RequestParam @NotBlank String platform,
            @RequestParam(required = false) String arch,
            @RequestParam(required = false) String target,
            @RequestParam(required = false) String assetKind,
            @RequestParam(required = false) String distributionType,
            @RequestParam(required = false) String variant,
            @RequestParam(required = false) String packageType,
            @RequestParam(required = false) String checksumType,
            @RequestParam(required = false) String checksum,
            @RequestParam(required = false) String signature,
            @RequestParam(required = false) String metadata,
            @RequestPart("file") MultipartFile file
    ) {
        log.info("上传发布资产: event=system.release action=upload-asset status=received appId={} releaseId={} platform={} fileSize={}", appId, releaseId, platform, file == null ? 0 : file.getSize());
        return appReleaseConvert.toVo(appReleaseService.uploadAsset(
                appId, releaseId, platform, arch, target, assetKind, distributionType, variant,
                packageType, checksumType, checksum, signature, metadata, file));
    }

    @PutMapping("/assets/status")
    @Operation(summary = "更新安装包资产状态")
    @RequirePermission("im:release")
    public Boolean updateAssetStatus(@Valid @RequestBody AppReleaseRequest.AssetStatus request) {
        log.info("更新安装包资产状态: event=system.release action=update-asset-status status=received id={} assetStatus={}", request.id(), request.status());
        return appReleaseService.updateAssetStatus(request);
    }

    @DeleteMapping("/assets/{id}")
    @Operation(summary = "删除安装包资产元数据")
    @RequirePermission("im:release")
    public Boolean deleteAsset(@PathVariable @NotNull Long id) {
        log.info("删除安装包资产元数据: event=system.release action=delete-asset status=received id={}", id);
        return appReleaseService.deleteAsset(id);
    }

    @GetMapping("/tauri/{appCode}/latest.json")
    @Operation(summary = "Tauri 静态 latest.json")
    public AppReleaseVo.TauriLatest latestJson(
            @PathVariable @NotBlank String appCode,
            @RequestParam(defaultValue = "stable") String channel
    ) {
        log.debug("Tauri 静态 latest.json: event=system.release action=tauri-latest status=received appCode={} channel={}", appCode, channel);
        return appReleaseService.latestJson(appCode, channel);
    }

    @GetMapping("/public/{appCode}/latest")
    @Operation(summary = "通用最新发布版本")
    public AppReleaseVo.GenericLatest latest(
            @PathVariable @NotBlank String appCode,
            @RequestParam(defaultValue = "stable") String channel,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String arch,
            @RequestParam(required = false) String packageType
    ) {
        log.debug("通用最新发布版本: event=system.release action=latest status=received appCode={} channel={} platform={}", appCode, channel, platform);
        return appReleaseService.latest(appCode, channel, platform, arch, packageType);
    }

    @GetMapping("/tauri/{appCode}/{target}/{arch}/{currentVersion}")
    @Operation(summary = "Tauri 动态更新检查")
    public ResponseEntity<AppReleaseVo.TauriUpdate> tauriUpdate(
            @PathVariable @NotBlank String appCode,
            @PathVariable @NotBlank String target,
            @PathVariable @NotBlank String arch,
            @PathVariable @NotBlank String currentVersion,
            @RequestParam(defaultValue = "stable") String channel,
            HttpServletRequest request
    ) {
        log.debug("Tauri 动态更新检查: event=system.release action=tauri-update status=received appCode={} target={} arch={} currentVersion={}", appCode, target, arch, currentVersion);
        return appReleaseService.tauriUpdate(
                        appCode,
                        channel,
                        target,
                        arch,
                        currentVersion,
                        clientIp(request),
                        request.getHeader("User-Agent"))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
