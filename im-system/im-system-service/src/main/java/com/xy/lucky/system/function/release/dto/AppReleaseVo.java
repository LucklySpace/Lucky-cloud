package com.xy.lucky.system.function.release.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.Map;

public final class AppReleaseVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private AppReleaseVo() {
    }

    @Schema(description = "应用")
    public record App(
            @Schema(description = "应用ID") Long id,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "应用名称") String appName,
            @Schema(description = "应用类型") String appType,
            @Schema(description = "Bundle ID / Package Name") String bundleId,
            @Schema(description = "描述") String description,
            @Schema(description = "状态") Short status,
            @Schema(description = "图标 URL") String iconUrl,
            @Schema(description = "负责人") String ownerName,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "发布版本")
    public record Release(
            @Schema(description = "发布ID") Long id,
            @Schema(description = "应用ID") Long appId,
            @Schema(description = "应用名称") String appName,
            @Schema(description = "版本号") String version,
            @Schema(description = "Git Tag / 发布标签") String tagName,
            @Schema(description = "发布标题") String releaseName,
            @Schema(description = "目标分支或 Commit") String targetCommitish,
            @Schema(description = "构建号") Integer buildNumber,
            @Schema(description = "渠道") String channel,
            @Schema(description = "发布状态") Short releaseStatus,
            @Schema(description = "是否草稿") Boolean draft,
            @Schema(description = "是否预发布") Boolean prerelease,
            @Schema(description = "是否强制更新") Boolean forceUpdate,
            @Schema(description = "是否允许降级") Boolean allowDowngrade,
            @Schema(description = "灰度比例") Integer rolloutPercent,
            @Schema(description = "最低系统版本") String minOsVersion,
            @Schema(description = "最低客户端版本") String minAppVersion,
            @Schema(description = "发布说明") String releaseNotes,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "发布时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime publishTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "过期时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime expireTime,
            @Schema(description = "灰度策略 JSON") String grayStrategy,
            @Schema(description = "源码包或发布页 URL") String sourceCodeUrl,
            @Schema(description = "资产数量") Long assetCount,
            @Schema(description = "下载次数") Long downloadCount,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "安装包资产")
    public record Asset(
            @Schema(description = "资产ID") Long id,
            @Schema(description = "应用ID") Long appId,
            @Schema(description = "发布ID") Long releaseId,
            @Schema(description = "平台") String platform,
            @Schema(description = "架构") String arch,
            @Schema(description = "目标标识，例如 windows-x86_64 / android-arm64-v8a / ios-universal") String target,
            @Schema(description = "资产类型") String assetKind,
            @Schema(description = "分发类型") String distributionType,
            @Schema(description = "变体") String variant,
            @Schema(description = "安装包类型") String packageType,
            @Schema(description = "文件名") String fileName,
            @Schema(description = "Bucket") String bucketName,
            @Schema(description = "对象 Key") String objectKey,
            @Schema(description = "下载地址") String downloadUrl,
            @Schema(description = "Content-Type") String contentType,
            @Schema(description = "文件大小") Long fileSize,
            @Schema(description = "校验类型") String checksumType,
            @Schema(description = "校验值") String checksum,
            @Schema(description = "签名内容") String signature,
            @Schema(description = "扩展元数据 JSON") String metadata,
            @Schema(description = "下载次数") Integer downloadCount,
            @Schema(description = "状态") Short status,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-14 10:20:30") LocalDateTime createTime
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "通用发布更新响应")
    public record GenericLatest(
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "版本号") String version,
            @Schema(description = "Git Tag / 发布标签") String tagName,
            @Schema(description = "发布标题") String releaseName,
            @Schema(description = "渠道") String channel,
            @Schema(description = "是否预发布") Boolean prerelease,
            @Schema(description = "是否强制更新") Boolean forceUpdate,
            @Schema(description = "是否允许降级") Boolean allowDowngrade,
            @Schema(description = "灰度比例") Integer rolloutPercent,
            @Schema(description = "更新说明") String notes,
            @JsonProperty("published_at")
            @Schema(description = "RFC3339 发布时间") String publishedAt,
            @Schema(description = "发布资产") java.util.List<GenericAsset> assets
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "通用发布资产")
    public record GenericAsset(
            @Schema(description = "资产ID") Long id,
            @Schema(description = "文件名") String name,
            @Schema(description = "平台") String platform,
            @Schema(description = "架构") String arch,
            @Schema(description = "目标标识") String target,
            @Schema(description = "资产类型") String assetKind,
            @Schema(description = "分发类型") String distributionType,
            @Schema(description = "变体") String variant,
            @Schema(description = "包类型") String packageType,
            @Schema(description = "内容类型") String contentType,
            @Schema(description = "文件大小") Long size,
            @Schema(description = "校验类型") String checksumType,
            @Schema(description = "校验值") String checksum,
            @Schema(description = "下载地址") String downloadUrl,
            @Schema(description = "扩展元数据 JSON") String metadata
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "客户端更新检查结果")
    public record ReleaseCheck(
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "发布渠道") String channel,
            @Schema(description = "客户端当前版本") String currentVersion,
            @Schema(description = "客户端当前构建号") Integer currentBuildNumber,
            @Schema(description = "最新版本") String version,
            @Schema(description = "最新构建号") Integer buildNumber,
            @Schema(description = "是否强制更新") Boolean forceUpdate,
            @Schema(description = "是否必须使用全量包") Boolean fullPackageRequired,
            @Schema(description = "最低操作系统版本") String minOsVersion,
            @Schema(description = "最低可增量升级客户端版本") String minAppVersion,
            @Schema(description = "更新说明") String notes,
            @JsonProperty("published_at")
            @Schema(description = "RFC3339 发布时间") String publishedAt,
            @Schema(description = "与当前平台、架构和分发变体匹配的资产") GenericAsset asset
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Tauri 动态更新响应")
    public record TauriUpdate(
            @Schema(description = "版本号") String version,
            @JsonProperty("pub_date")
            @Schema(description = "RFC3339 发布时间") String pubDate,
            @Schema(description = "安装包下载地址") String url,
            @Schema(description = "Tauri .sig 文件内容") String signature,
            @Schema(description = "更新说明") String notes
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Tauri 静态 latest.json 响应")
    public record TauriLatest(
            @Schema(description = "版本号") String version,
            @Schema(description = "更新说明") String notes,
            @JsonProperty("pub_date")
            @Schema(description = "RFC3339 发布时间") String pubDate,
            @Schema(description = "平台安装包 Map") Map<String, TauriPlatform> platforms
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Tauri 平台安装包")
    public record TauriPlatform(
            @Schema(description = "Tauri .sig 文件内容") String signature,
            @Schema(description = "安装包下载地址") String url
    ) {
    }
}
