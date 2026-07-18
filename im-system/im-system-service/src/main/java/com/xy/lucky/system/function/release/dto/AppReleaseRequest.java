package com.xy.lucky.system.function.release.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public final class AppReleaseRequest {
    private AppReleaseRequest() {
    }

    @Schema(description = "保存应用")
    public record SaveApp(
            @Schema(description = "应用ID，新增为空") Long id,
            @NotBlank @Schema(description = "应用编码，例如 im-desktop") String appCode,
            @NotBlank @Schema(description = "应用名称") String appName,
            @NotBlank @Schema(description = "应用类型：desktop/mobile/web") String appType,
            @Schema(description = "Bundle ID / Package Name") String bundleId,
            @Schema(description = "描述") String description,
            @Schema(description = "状态：0停用 1启用") Short status,
            @Schema(description = "图标 URL") String iconUrl,
            @Schema(description = "负责人") String ownerName
    ) {
    }

    @Schema(description = "保存发布版本")
    public record SaveRelease(
            @Schema(description = "发布ID，新增为空") Long id,
            @NotNull @Schema(description = "应用ID") Long appId,
            @NotBlank @Schema(description = "版本号，SemVer，例如 1.2.3") String version,
            @Schema(description = "Git Tag，例如 v1.2.3；为空时默认 v + version") String tagName,
            @Schema(description = "发布标题，例如 Lucky IM 1.2.3") String releaseName,
            @Schema(description = "目标分支或 Commit，例如 main / 7f3c2a1") String targetCommitish,
            @Schema(description = "构建号") Integer buildNumber,
            @NotBlank @Schema(description = "发布渠道：stable/beta/canary") String channel,
            @Schema(description = "状态：0草稿 1已发布 2暂停 3下线") Short releaseStatus,
            @Schema(description = "是否草稿；草稿不会被 latest 接口返回") Boolean draft,
            @Schema(description = "是否预发布") Boolean prerelease,
            @Schema(description = "是否强制更新") Boolean forceUpdate,
            @Schema(description = "是否允许降级") Boolean allowDowngrade,
            @Min(0) @Max(100) @Schema(description = "灰度比例 0-100") Integer rolloutPercent,
            @Schema(description = "最低系统版本") String minOsVersion,
            @Schema(description = "最低客户端版本") String minAppVersion,
            @Schema(description = "发布说明") String releaseNotes,
            @JsonFormat(pattern = AppReleaseVo.DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime publishTime,
            @JsonFormat(pattern = AppReleaseVo.DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime expireTime,
            @Schema(description = "灰度策略 JSON，例如 userIds/ipRanges/regions") String grayStrategy,
            @Schema(description = "源码包或发布页 URL") String sourceCodeUrl
    ) {
    }

    @Schema(description = "保存发布资产")
    public record SaveAsset(
            @Schema(description = "资产ID，新增为空") Long id,
            @NotNull @Schema(description = "应用ID") Long appId,
            @NotNull @Schema(description = "发布ID") Long releaseId,
            @NotBlank @Schema(description = "平台：generic/windows/macos/linux/android/ios/web") String platform,
            @Schema(description = "架构：x86_64/aarch64/arm64/armeabi-v7a/universal/noarch") String arch,
            @Schema(description = "自定义目标；为空时使用 platform-arch") String target,
            @Schema(description = "资产类型：installer/mobile_package/manifest/symbol/source/other") String assetKind,
            @Schema(description = "分发类型：generic/tauri/flutter/android/ios/desktop") String distributionType,
            @Schema(description = "变体：store/internal/enterprise/full/lite/debug/release") String variant,
            @Schema(description = "安装包类型：apk/aab/ipa/exe/msi/dmg/pkg/appimage/deb/rpm/zip/tar.gz/json") String packageType,
            @Schema(description = "文件名") String fileName,
            @Schema(description = "Bucket") String bucketName,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "下载地址") String downloadUrl,
            @Schema(description = "Content-Type") String contentType,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "校验类型：sha256/md5") String checksumType,
            @Schema(description = "校验值") String checksum,
            @Schema(description = "签名内容，例如 Tauri .sig / detached signature") String signature,
            @Schema(description = "扩展元数据 JSON，例如 minSdk/supportedAbi/storeTrack") String metadata,
            @Schema(description = "状态：0禁用 1启用") Short status
    ) {
    }

    @Schema(description = "发布状态变更")
    public record ReleaseStatus(
            @NotNull @Schema(description = "发布ID") Long id,
            @NotNull @Schema(description = "状态：0草稿 1已发布 2暂停 3下线") Short status
    ) {
    }

    @Schema(description = "资产状态变更")
    public record AssetStatus(
            @NotNull @Schema(description = "资产ID") Long id,
            @NotNull @Schema(description = "状态：0禁用 1启用") Short status
    ) {
    }
}
