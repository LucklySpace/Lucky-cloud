package com.xy.lucky.system.function.release.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.media.dto.StoredObject;
import com.xy.lucky.system.function.media.service.OssStorageService;
import com.xy.lucky.system.function.release.domain.ImAppPo;
import com.xy.lucky.system.function.release.domain.ImAppReleaseAssetPo;
import com.xy.lucky.system.function.release.domain.ImAppReleaseDownloadPo;
import com.xy.lucky.system.function.release.domain.ImAppReleasePo;
import com.xy.lucky.system.function.release.dto.AppQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseAssetQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseQuery;
import com.xy.lucky.system.function.release.dto.AppReleaseRequest;
import com.xy.lucky.system.function.release.dto.AppReleaseVo;
import com.xy.lucky.system.function.release.mapper.ImAppMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseAssetMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseDownloadMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AppReleaseService {
    private static final short STATUS_ENABLED = 1;
    private static final short RELEASE_PUBLISHED = 1;
    private static final DateTimeFormatter RFC3339 = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final Pattern VERSION_PATTERN = Pattern.compile("^v?\\d+(\\.\\d+){1,3}([+-][0-9A-Za-z.-]+)?$");
    private static final Pattern COMMIT_PATTERN = Pattern.compile("^[0-9A-Za-z._/-]{1,128}$");
    private static final Set<String> APP_TYPES = Set.of("desktop", "mobile", "web", "server", "cli");
    private static final Set<String> CHANNELS = Set.of("stable", "beta", "alpha", "canary", "nightly", "internal", "store");
    private static final Set<String> PLATFORMS = Set.of(
            "generic", "windows", "macos", "darwin", "linux", "android", "ios", "web");
    private static final Set<String> ARCHES = Set.of(
            "noarch", "universal", "x86", "x64", "x86_64", "amd64", "arm", "armv7",
            "armeabi-v7a", "arm64", "aarch64", "arm64-v8a");
    private static final Set<String> ASSET_KINDS = Set.of(
            "installer", "mobile_package", "manifest", "updater", "symbol", "source", "signature", "other");
    private static final Set<String> DISTRIBUTION_TYPES = Set.of(
            "generic", "tauri", "flutter", "android", "ios", "desktop", "store", "enterprise", "internal");
    private static final Set<String> SUPPORTED_PACKAGES = Set.of(
            "apk", "aab", "ipa", "xcarchive", "plist",
            "exe", "msi", "dmg", "pkg", "appimage", "deb", "rpm",
            "zip", "tar.gz", "tgz", "json", "yml", "yaml", "sig", "sha256", "txt");

    private final ImAppMapper appMapper;
    private final ImAppReleaseMapper releaseMapper;
    private final ImAppReleaseAssetMapper assetMapper;
    private final ImAppReleaseDownloadMapper downloadMapper;
    private final OssStorageService ossStorageService;
    private final ObjectMapper objectMapper;

    public Page<ImAppPo> pageApps(AppQuery query) {
        QueryWrapper<ImAppPo> wrapper = new QueryWrapper<ImAppPo>()
                .eq("deleted", false)
                .eq(StringUtils.hasText(query.appType()), "app_type", query.appType())
                .eq(query.status() != null, "status", query.status())
                .orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "app_code", "app_name", "bundle_id", "owner_name");
        return AdminPageSupport.page(appMapper, wrapper, query);
    }

    public List<LookupOption> appOptions(String keyword) {
        QueryWrapper<ImAppPo> wrapper = new QueryWrapper<ImAppPo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .orderByAsc("app_code");
        AdminPageSupport.likeKeyword(wrapper, keyword, "app_code", "app_name", "bundle_id");
        return appMapper.selectList(wrapper).stream()
                .limit(30)
                .map(app -> new LookupOption(app.getId(), app.getAppName() + " / " + app.getAppCode()))
                .toList();
    }

    public ImAppPo getApp(Long id) {
        return appMapper.selectById(id);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveApp(ImAppPo po) {
        validateApp(po);
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        po.setAppCode(normalizeRequired(po.getAppCode(), "应用编码"));
        po.setAppType(normalizeRequired(po.getAppType(), "应用类型"));
        if (po.getStatus() == null) {
            po.setStatus(STATUS_ENABLED);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return appMapper.insert(po) > 0;
        }
        return appMapper.updateById(po) > 0;
    }

    public Page<ImAppReleasePo> pageReleases(AppReleaseQuery query) {
        QueryWrapper<ImAppReleasePo> wrapper = new QueryWrapper<ImAppReleasePo>()
                .eq("deleted", false)
                .eq(query.appId() != null, "app_id", query.appId())
                .eq(StringUtils.hasText(query.channel()), "channel", query.channel())
                .eq(query.releaseStatus() != null, "release_status", query.releaseStatus())
                .orderByDesc("publish_time")
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "version", "tag_name", "release_name", "release_notes");
        return AdminPageSupport.page(releaseMapper, wrapper, query);
    }

    public ImAppReleasePo getRelease(Long id) {
        return releaseMapper.selectById(id);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveRelease(ImAppReleasePo po) {
        if (appMapper.selectById(po.getAppId()) == null) {
            throw new IllegalArgumentException("应用不存在");
        }
        validateRelease(po);
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        po.setVersion(normalizeVersionText(po.getVersion()));
        po.setChannel(normalizeRequired(po.getChannel(), "发布渠道"));
        po.setTargetCommitish(normalizeNullable(po.getTargetCommitish()));
        if (po.getReleaseStatus() == null) {
            po.setReleaseStatus((short) 0);
        }
        if (!StringUtils.hasText(po.getTagName())) {
            po.setTagName("v" + po.getVersion());
        }
        if (!StringUtils.hasText(po.getReleaseName())) {
            po.setReleaseName(po.getTagName());
        }
        if (!StringUtils.hasText(po.getTargetCommitish())) {
            po.setTargetCommitish("main");
        }
        if (po.getDraft() == null) {
            po.setDraft(po.getReleaseStatus() == 0);
        }
        if (po.getPrerelease() == null) {
            po.setPrerelease(false);
        }
        if (po.getForceUpdate() == null) {
            po.setForceUpdate(false);
        }
        if (po.getAllowDowngrade() == null) {
            po.setAllowDowngrade(false);
        }
        if (po.getRolloutPercent() == null) {
            po.setRolloutPercent(100);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return releaseMapper.insert(po) > 0;
        }
        return releaseMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateReleaseStatus(AppReleaseRequest.ReleaseStatus request) {
        ImAppReleasePo po = releaseMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("发布版本不存在");
        }
        if (request.status() == RELEASE_PUBLISHED && enabledAssets(po.getId()).isEmpty()) {
            throw new IllegalStateException("发布版本至少需要一个可用安装包资产");
        }
        po.setReleaseStatus(request.status());
        if (request.status() == RELEASE_PUBLISHED) {
            po.setDraft(false);
        } else if (request.status() == 0) {
            po.setDraft(true);
        }
        po.setUpdateTime(LocalDateTime.now());
        if (request.status() == RELEASE_PUBLISHED && po.getPublishTime() == null) {
            po.setPublishTime(LocalDateTime.now());
        }
        return releaseMapper.updateById(po) > 0;
    }

    public Page<ImAppReleaseAssetPo> pageAssets(AppReleaseAssetQuery query) {
        QueryWrapper<ImAppReleaseAssetPo> wrapper = new QueryWrapper<ImAppReleaseAssetPo>()
                .eq("deleted", false)
                .eq(query.appId() != null, "app_id", query.appId())
                .eq(query.releaseId() != null, "release_id", query.releaseId())
                .eq(StringUtils.hasText(query.platform()), "platform", query.platform())
                .eq(StringUtils.hasText(query.arch()), "arch", query.arch())
                .eq(query.status() != null, "status", query.status())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "file_name", "target", "checksum", "object_key");
        return AdminPageSupport.page(assetMapper, wrapper, query);
    }

    public ImAppReleaseAssetPo getAsset(Long id) {
        return assetMapper.selectById(id);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveAsset(ImAppReleaseAssetPo po) {
        validateAssetOwner(po.getAppId(), po.getReleaseId());
        validateAssetMetadata(po);
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        po.setTarget(resolveTarget(po.getPlatform(), po.getArch(), po.getTarget()));
        po.setPlatform(normalize(StringUtils.hasText(po.getPlatform()) ? po.getPlatform() : "generic"));
        po.setArch(normalize(StringUtils.hasText(po.getArch()) ? po.getArch() : "noarch"));
        if (!StringUtils.hasText(po.getAssetKind())) {
            po.setAssetKind("installer");
        }
        if (!StringUtils.hasText(po.getDistributionType())) {
            po.setDistributionType("generic");
        }
        if (!StringUtils.hasText(po.getPackageType()) && StringUtils.hasText(po.getFileName())) {
            po.setPackageType(inferPackageType(po.getFileName()));
        }
        if (po.getStatus() == null) {
            po.setStatus(STATUS_ENABLED);
        }
        if (po.getDownloadCount() == null) {
            po.setDownloadCount(0);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            return assetMapper.insert(po) > 0;
        }
        return assetMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public ImAppReleaseAssetPo uploadAsset(Long appId, Long releaseId, String platform, String arch, String target,
                                           String assetKind, String distributionType, String variant, String packageType,
                                           String checksumType, String checksum, String signature, String metadata,
                                           MultipartFile file) {
        validateAssetOwner(appId, releaseId);
        validatePackage(file);
        validateJson(metadata, "资产元数据");
        String normalizedPlatform = normalize(StringUtils.hasText(platform) ? platform : "generic");
        String normalizedArch = normalize(StringUtils.hasText(arch) ? arch : "noarch");
        String resolvedTarget = resolveTarget(normalizedPlatform, normalizedArch, target);
        String normalizedPackageType = StringUtils.hasText(packageType) ? normalize(packageType) : inferPackageType(file.getOriginalFilename());
        String normalizedDistributionType = StringUtils.hasText(distributionType) ? normalize(distributionType) : inferDistributionType(normalizedPlatform);
        String normalizedAssetKind = StringUtils.hasText(assetKind) ? normalize(assetKind) : inferAssetKind(normalizedPackageType, file.getOriginalFilename());
        validatePackageFields(normalizedPlatform, normalizedArch, normalizedAssetKind, normalizedDistributionType, normalizedPackageType);
        String computedChecksum = sha256(file);
        verifyChecksum(checksumType, checksum, computedChecksum);
        validateSignatureRequirement(normalizedDistributionType, normalizedAssetKind, normalizedPackageType, signature);
        String prefix = "app-release/" + appId + "/" + releaseId + "/" + normalizedPlatform + "/" + normalizedArch;
        StoredObject object = ossStorageService.uploadFile(file, prefix, computedChecksum);
        ImAppReleaseAssetPo po = new ImAppReleaseAssetPo();
        po.setAppId(appId);
        po.setReleaseId(releaseId);
        po.setPlatform(normalizedPlatform);
        po.setArch(normalizedArch);
        po.setTarget(resolvedTarget);
        po.setAssetKind(normalizedAssetKind);
        po.setDistributionType(normalizedDistributionType);
        po.setVariant(normalizeNullable(variant));
        po.setPackageType(normalizedPackageType);
        po.setFileName(file.getOriginalFilename());
        po.setBucketName(object.bucket());
        po.setObjectKey(object.objectKey());
        po.setDownloadUrl(object.url());
        po.setContentType(object.contentType());
        po.setFileSize(object.size());
        po.setChecksumType("sha256");
        po.setChecksum(computedChecksum);
        po.setSignature(signature);
        po.setMetadata(metadata);
        po.setStatus(STATUS_ENABLED);
        po.setDownloadCount(0);
        saveAsset(po);
        return po;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateAssetStatus(AppReleaseRequest.AssetStatus request) {
        ImAppReleaseAssetPo po = assetMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("发布资产不存在");
        }
        po.setStatus(request.status());
        po.setUpdateTime(LocalDateTime.now());
        return assetMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteAsset(Long id) {
        ImAppReleaseAssetPo po = assetMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return assetMapper.updateById(po) > 0;
    }

    public AppReleaseVo.TauriLatest latestJson(String appCode, String channel) {
        ImAppReleasePo release = findLatestRelease(appCode, channel).orElseThrow(() -> new IllegalArgumentException("暂无可用发布版本"));
        List<ImAppReleaseAssetPo> assets = enabledAssets(release.getId());
        Map<String, AppReleaseVo.TauriPlatform> platforms = new HashMap<>();
        for (ImAppReleaseAssetPo asset : assets) {
            if (StringUtils.hasText(asset.getDownloadUrl()) && StringUtils.hasText(asset.getSignature())) {
                platforms.put(asset.getTarget(), new AppReleaseVo.TauriPlatform(asset.getSignature(), asset.getDownloadUrl()));
            }
        }
        return new AppReleaseVo.TauriLatest(release.getVersion(), release.getReleaseNotes(), rfc3339(release.getPublishTime()), platforms);
    }

    public AppReleaseVo.GenericLatest latest(String appCode, String channel, String platform, String arch,
                                             String packageType) {
        ImAppReleasePo release = findLatestRelease(appCode, channel).orElseThrow(() -> new IllegalArgumentException("暂无可用发布版本"));
        String normalizedPlatform = normalize(platform);
        String normalizedArch = normalize(arch);
        String normalizedPackageType = normalize(packageType);
        List<AppReleaseVo.GenericAsset> assets = enabledAssets(release.getId()).stream()
                .filter(asset -> !StringUtils.hasText(normalizedPlatform) || normalizedPlatform.equals(asset.getPlatform()))
                .filter(asset -> !StringUtils.hasText(normalizedArch) || normalizedArch.equals(asset.getArch()))
                .filter(asset -> !StringUtils.hasText(normalizedPackageType) || normalizedPackageType.equals(normalize(asset.getPackageType())))
                .map(asset -> new AppReleaseVo.GenericAsset(
                        asset.getId(),
                        asset.getFileName(),
                        asset.getPlatform(),
                        asset.getArch(),
                        asset.getTarget(),
                        asset.getAssetKind(),
                        asset.getDistributionType(),
                        asset.getVariant(),
                        asset.getPackageType(),
                        asset.getContentType(),
                        asset.getFileSize(),
                        asset.getChecksumType(),
                        asset.getChecksum(),
                        asset.getDownloadUrl(),
                        asset.getMetadata()))
                .toList();
        return new AppReleaseVo.GenericLatest(
                appCode,
                release.getVersion(),
                release.getTagName(),
                release.getReleaseName(),
                release.getChannel(),
                release.getPrerelease(),
                release.getForceUpdate(),
                release.getAllowDowngrade(),
                release.getRolloutPercent(),
                release.getReleaseNotes(),
                rfc3339(release.getPublishTime()),
                assets);
    }

    /**
     * 桌面和移动端共用的更新决策。只有“版本更高 + 命中灰度 + 有匹配资产”才返回结果，
     * 其余情况由控制器统一转成 204，客户端不会把网络成功误报成“有更新”。
     */
    public Optional<AppReleaseVo.ReleaseCheck> checkUpdate(
            String appCode, String channel, String currentVersion, Integer currentBuildNumber,
            String platform, String arch, String packageType, String variant, String deviceId,
            String clientIp, String userAgent) {
        ReleaseVersion current = ReleaseVersion.parse(currentVersion);
        String normalizedChannel = normalizeRequired(channel, "发布渠道");
        if (!CHANNELS.contains(normalizedChannel)) {
            throw new IllegalArgumentException("发布渠道不支持");
        }
        ImAppReleasePo release = findLatestRelease(appCode, normalizedChannel).orElse(null);
        if (release == null) return Optional.empty();

        int versionCompared = ReleaseVersion.parse(release.getVersion()).compareTo(current);
        int localBuild = currentBuildNumber == null ? 0 : Math.max(0, currentBuildNumber);
        int remoteBuild = release.getBuildNumber() == null ? 0 : release.getBuildNumber();
        // 公共更新检查绝不主动向客户端下发相同或更低版本。allowDowngrade 只描述安装策略，
        // 不能把常规自动更新变成降级入口。
        if (versionCompared < 0 || (versionCompared == 0 && remoteBuild <= localBuild)) {
            return Optional.empty();
        }
        if (!inRollout(release, deviceId, clientIp, userAgent)) return Optional.empty();

        boolean fullPackageRequired = StringUtils.hasText(release.getMinAppVersion())
                && current.compareTo(ReleaseVersion.parse(release.getMinAppVersion())) < 0;
        ImAppReleaseAssetPo asset = selectClientAsset(
                release.getId(), platform, arch, packageType, variant).orElse(null);
        if (asset == null || !StringUtils.hasText(asset.getDownloadUrl())) return Optional.empty();

        return Optional.of(new AppReleaseVo.ReleaseCheck(
                appCode,
                normalizedChannel,
                currentVersion,
                localBuild,
                release.getVersion(),
                remoteBuild,
                Boolean.TRUE.equals(release.getForceUpdate()),
                fullPackageRequired,
                release.getMinOsVersion(),
                release.getMinAppVersion(),
                release.getReleaseNotes(),
                rfc3339(release.getPublishTime()),
                toGenericAsset(asset)));
    }

    @Transactional(transactionManager = "imTransactionManager")
    public Optional<AppReleaseVo.TauriUpdate> tauriUpdate(String appCode, String channel, String target, String arch,
                                                         String currentVersion, String clientIp, String userAgent) {
        return tauriUpdate(appCode, channel, target, arch, currentVersion, null, clientIp, userAgent);
    }

    public Optional<AppReleaseVo.TauriUpdate> tauriUpdate(String appCode, String channel, String target, String arch,
                                                         String currentVersion, String deviceId,
                                                         String clientIp, String userAgent) {
        Optional<ImAppReleasePo> releaseOpt = findLatestRelease(appCode, channel);
        if (releaseOpt.isEmpty()) {
            return Optional.empty();
        }
        ImAppReleasePo release = releaseOpt.get();
        if (ReleaseVersion.parse(release.getVersion()).compareTo(ReleaseVersion.parse(currentVersion)) <= 0) {
            return Optional.empty();
        }
        if (!inRollout(release, deviceId, clientIp, userAgent)) {
            return Optional.empty();
        }
        ImAppReleaseAssetPo asset = selectAsset(release.getId(), target, arch).orElse(null);
        if (asset == null || !StringUtils.hasText(asset.getDownloadUrl()) || !StringUtils.hasText(asset.getSignature())) {
            return Optional.empty();
        }
        return Optional.of(new AppReleaseVo.TauriUpdate(
                release.getVersion(),
                rfc3339(release.getPublishTime()),
                asset.getDownloadUrl(),
                asset.getSignature(),
                release.getReleaseNotes()));
    }

    private Optional<ImAppReleasePo> findLatestRelease(String appCode, String channel) {
        String normalizedChannel = StringUtils.hasText(channel) ? normalize(channel) : "stable";
        if (!CHANNELS.contains(normalizedChannel)) {
            throw new IllegalArgumentException("发布渠道不支持");
        }
        ImAppPo app = appMapper.selectOne(new QueryWrapper<ImAppPo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .eq("app_code", appCode)
                .last("LIMIT 1"));
        if (app == null) {
            return Optional.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        List<ImAppReleasePo> releases = releaseMapper.selectList(new QueryWrapper<ImAppReleasePo>()
                .eq("deleted", false)
                .eq("app_id", app.getId())
                .eq("channel", normalizedChannel)
                .eq("release_status", RELEASE_PUBLISHED)
                .ne("draft", true)
                .le("publish_time", now)
                .and(w -> w.isNull("expire_time").or().gt("expire_time", now)));
        return releases.stream()
                // stable 渠道不接受被误标为正式渠道的预发布记录，避免污染正式用户。
                .filter(release -> !"stable".equals(normalizedChannel) || !Boolean.TRUE.equals(release.getPrerelease()))
                .max(Comparator
                .comparing(ImAppReleasePo::getVersion, AppReleaseService::compareVersion)
                .thenComparing(po -> po.getBuildNumber() == null ? 0 : po.getBuildNumber()));
    }

    private List<ImAppReleaseAssetPo> enabledAssets(Long releaseId) {
        return assetMapper.selectList(new QueryWrapper<ImAppReleaseAssetPo>()
                .eq("deleted", false)
                .eq("status", STATUS_ENABLED)
                .eq("release_id", releaseId)
                .orderByAsc("target"));
    }

    private Optional<ImAppReleaseAssetPo> selectAsset(Long releaseId, String target, String arch) {
        List<ImAppReleaseAssetPo> assets = enabledAssets(releaseId);
        String normalizedTarget = normalize(target);
        String normalizedArch = normalize(arch);
        return assets.stream()
                .filter(asset -> normalizedTarget.equals(asset.getTarget())
                        || (normalizedTarget.equals(asset.getPlatform()) && normalizedArch.equals(asset.getArch())))
                .findFirst();
    }

    private Optional<ImAppReleaseAssetPo> selectClientAsset(Long releaseId, String platform, String arch,
                                                           String packageType, String variant) {
        String normalizedPlatform = normalizeRequired(platform, "客户端平台");
        if (!PLATFORMS.contains(normalizedPlatform)) {
            throw new IllegalArgumentException("客户端平台不支持");
        }
        String normalizedArch = normalize(arch);
        String normalizedPackage = normalize(packageType);
        String normalizedVariant = normalize(variant);
        return enabledAssets(releaseId).stream()
                // 通用客户端只能消费可直接安装/跳转的资产；manifest、签名、符号表及
                // Tauri updater 由各自专用链路处理，不能误选成移动端安装包。
                .filter(asset -> !StringUtils.hasText(asset.getAssetKind())
                        || Set.of("installer", "mobile_package", "other").contains(normalize(asset.getAssetKind())))
                .filter(asset -> normalizedPlatform.equals(normalize(asset.getPlatform()))
                        || "generic".equals(normalize(asset.getPlatform())))
                .filter(asset -> !StringUtils.hasText(normalizedArch)
                        || normalizedArch.equals(normalize(asset.getArch()))
                        || Set.of("universal", "noarch").contains(normalize(asset.getArch())))
                .filter(asset -> !StringUtils.hasText(normalizedPackage)
                        || normalizedPackage.equals(normalize(asset.getPackageType())))
                .filter(asset -> !StringUtils.hasText(normalizedVariant)
                        || normalizedVariant.equals(normalize(asset.getVariant())))
                .max(Comparator.comparingInt(asset -> assetMatchScore(
                        asset, normalizedPlatform, normalizedArch, normalizedVariant)));
    }

    private int assetMatchScore(ImAppReleaseAssetPo asset, String platform, String arch, String variant) {
        int score = platform.equals(normalize(asset.getPlatform())) ? 100 : 0;
        if (StringUtils.hasText(arch) && arch.equals(normalize(asset.getArch()))) score += 20;
        if (StringUtils.hasText(variant) && variant.equals(normalize(asset.getVariant()))) score += 10;
        return score;
    }

    private AppReleaseVo.GenericAsset toGenericAsset(ImAppReleaseAssetPo asset) {
        return new AppReleaseVo.GenericAsset(
                asset.getId(), asset.getFileName(), asset.getPlatform(), asset.getArch(), asset.getTarget(),
                asset.getAssetKind(), asset.getDistributionType(), asset.getVariant(), asset.getPackageType(),
                asset.getContentType(), asset.getFileSize(), asset.getChecksumType(), asset.getChecksum(),
                asset.getDownloadUrl(), asset.getMetadata());
    }

    private void validateAssetOwner(Long appId, Long releaseId) {
        if (appId == null || releaseId == null) {
            throw new IllegalArgumentException("应用与发布版本不能为空");
        }
        ImAppReleasePo release = releaseMapper.selectById(releaseId);
        if (release == null || !release.getAppId().equals(appId)) {
            throw new IllegalArgumentException("发布版本与应用不匹配");
        }
    }

    private void validatePackage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("发布资产不能为空");
        }
        String name = file.getOriginalFilename();
        String packageType = inferPackageType(name);
        if (!StringUtils.hasText(name) || !SUPPORTED_PACKAGES.contains(packageType)) {
            throw new IllegalArgumentException("发布资产格式不支持");
        }
    }

    private void validateApp(ImAppPo po) {
        if (po == null) {
            throw new IllegalArgumentException("应用不能为空");
        }
        String appType = normalizeRequired(po.getAppType(), "应用类型");
        if (!APP_TYPES.contains(appType)) {
            throw new IllegalArgumentException("应用类型不支持");
        }
    }

    private void validateRelease(ImAppReleasePo po) {
        if (po == null) {
            throw new IllegalArgumentException("发布版本不能为空");
        }
        String version = normalizeVersionText(po.getVersion());
        if (!VERSION_PATTERN.matcher(version).matches()) {
            throw new IllegalArgumentException("版本号格式不正确");
        }
        String channel = normalizeRequired(po.getChannel(), "发布渠道");
        if (!CHANNELS.contains(channel)) {
            throw new IllegalArgumentException("发布渠道不支持");
        }
        Integer rollout = po.getRolloutPercent();
        if (rollout != null && (rollout < 0 || rollout > 100)) {
            throw new IllegalArgumentException("灰度比例必须在 0~100 之间");
        }
        if (StringUtils.hasText(po.getTargetCommitish()) && !COMMIT_PATTERN.matcher(po.getTargetCommitish()).matches()) {
            throw new IllegalArgumentException("构建来源格式不正确");
        }
        if (po.getPublishTime() != null && po.getExpireTime() != null
                && !po.getExpireTime().isAfter(po.getPublishTime())) {
            throw new IllegalArgumentException("过期时间必须晚于发布时间");
        }
        validateJson(po.getGrayStrategy(), "灰度策略");
    }

    private void validateAssetMetadata(ImAppReleaseAssetPo po) {
        if (po == null) {
            throw new IllegalArgumentException("发布资产不能为空");
        }
        String platform = normalizeRequired(po.getPlatform(), "平台");
        String arch = normalize(StringUtils.hasText(po.getArch()) ? po.getArch() : "noarch");
        String assetKind = StringUtils.hasText(po.getAssetKind()) ? normalize(po.getAssetKind()) : "installer";
        String distributionType = StringUtils.hasText(po.getDistributionType()) ? normalize(po.getDistributionType()) : "generic";
        String packageType = StringUtils.hasText(po.getPackageType()) ? normalize(po.getPackageType()) : inferPackageType(po.getFileName());
        validatePackageFields(platform, arch, assetKind, distributionType, packageType);
        validateSignatureRequirement(distributionType, assetKind, packageType, po.getSignature());
        validateJson(po.getMetadata(), "资产元数据");
    }

    private void validatePackageFields(String platform, String arch, String assetKind,
                                       String distributionType, String packageType) {
        if (!PLATFORMS.contains(platform)) {
            throw new IllegalArgumentException("平台不支持");
        }
        if (StringUtils.hasText(arch) && !ARCHES.contains(arch)) {
            throw new IllegalArgumentException("CPU 架构不支持");
        }
        if (!ASSET_KINDS.contains(assetKind)) {
            throw new IllegalArgumentException("资产类型不支持");
        }
        if (!DISTRIBUTION_TYPES.contains(distributionType)) {
            throw new IllegalArgumentException("分发类型不支持");
        }
        if (StringUtils.hasText(packageType) && !SUPPORTED_PACKAGES.contains(packageType)) {
            throw new IllegalArgumentException("安装包类型不支持");
        }
    }

    private void validateSignatureRequirement(String distributionType, String assetKind,
                                              String packageType, String signature) {
        boolean tauriInstaller = "tauri".equals(distributionType)
                && !"manifest".equals(assetKind)
                && !"signature".equals(assetKind)
                && !Set.of("json", "yml", "yaml", "plist", "sig", "sha256", "txt").contains(packageType);
        if (tauriInstaller && !StringUtils.hasText(signature)) {
            throw new IllegalArgumentException("Tauri 更新安装包必须提供签名");
        }
    }

    private void verifyChecksum(String checksumType, String checksum, String computedChecksum) {
        if (StringUtils.hasText(checksumType) && !"sha256".equalsIgnoreCase(checksumType.trim())) {
            throw new IllegalArgumentException("上传资产仅支持 sha256 校验");
        }
        if (StringUtils.hasText(checksum) && !computedChecksum.equalsIgnoreCase(checksum.trim())) {
            throw new IllegalArgumentException("文件 SHA-256 与传入校验值不一致");
        }
    }

    private String sha256(MultipartFile file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(file.getBytes()));
        } catch (Exception e) {
            throw new IllegalStateException("计算文件 SHA-256 失败", e);
        }
    }

    private void validateJson(String json, String fieldName) {
        if (!StringUtils.hasText(json)) {
            return;
        }
        try {
            objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException(fieldName + "必须是合法 JSON");
        }
    }

    private String inferPackageType(String fileName) {
        if (!StringUtils.hasText(fileName) || !fileName.contains(".")) {
            return "bundle";
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".tar.gz")) {
            return "tar.gz";
        }
        return lower.substring(lower.lastIndexOf('.') + 1);
    }

    private String inferAssetKind(String packageType, String fileName) {
        String type = StringUtils.hasText(packageType) ? normalize(packageType) : inferPackageType(fileName);
        if (Set.of("apk", "aab", "ipa").contains(type)) {
            return "mobile_package";
        }
        if (Set.of("json", "yml", "yaml", "plist").contains(type)) {
            return "manifest";
        }
        if (Set.of("sig", "sha256", "txt").contains(type)) {
            return "signature";
        }
        return "installer";
    }

    private String inferDistributionType(String platform) {
        if ("android".equals(platform) || "ios".equals(platform)) {
            return platform;
        }
        if ("windows".equals(platform) || "darwin".equals(platform) || "macos".equals(platform) || "linux".equals(platform)) {
            return "desktop";
        }
        return "generic";
    }

    private String resolveTarget(String platform, String arch, String target) {
        if (StringUtils.hasText(target)) {
            return normalize(target);
        }
        String normalizedPlatform = normalize(StringUtils.hasText(platform) ? platform : "generic");
        String normalizedArch = normalize(arch);
        if (!StringUtils.hasText(normalizedArch) || "noarch".equals(normalizedArch)) {
            return normalizedPlatform;
        }
        return normalizedPlatform + "-" + normalizedArch;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeRequired(String value, String fieldName) {
        String normalized = normalize(value);
        if (!StringUtils.hasText(normalized)) {
            throw new IllegalArgumentException(fieldName + "不能为空");
        }
        return normalized;
    }

    private String normalizeNullable(String value) {
        String normalized = normalize(value);
        return StringUtils.hasText(normalized) ? normalized : null;
    }

    private String normalizeVersionText(String value) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException("版本号不能为空");
        }
        String normalized = value.trim();
        // v/V 只属于展示 Tag，不写入版本字段；Tauri 与移动端均消费纯 SemVer。
        return normalized.startsWith("v") || normalized.startsWith("V")
                ? normalized.substring(1)
                : normalized;
    }

    private String rfc3339(LocalDateTime time) {
        LocalDateTime value = time == null ? LocalDateTime.now() : time;
        return value.atOffset(ZoneOffset.UTC).format(RFC3339);
    }

    private boolean inRollout(ImAppReleasePo release, String deviceId, String clientIp, String userAgent) {
        int percent = release.getRolloutPercent() == null ? 100 : release.getRolloutPercent();
        if (percent >= 100) {
            return true;
        }
        if (percent <= 0) {
            return false;
        }
        String identity = StringUtils.hasText(deviceId)
                ? deviceId.trim()
                : String.valueOf(clientIp) + "|" + String.valueOf(userAgent);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((release.getId() + "|" + identity).getBytes(StandardCharsets.UTF_8));
            int bucket = ((digest[0] & 0xff) << 8 | (digest[1] & 0xff)) % 100;
            return bucket < percent;
        } catch (Exception e) {
            throw new IllegalStateException("计算发布灰度桶失败", e);
        }
    }

    private void recordDownload(ImAppReleasePo release, ImAppReleaseAssetPo asset, String currentVersion,
                                String channel, String clientIp, String userAgent) {
        asset.setDownloadCount((asset.getDownloadCount() == null ? 0 : asset.getDownloadCount()) + 1);
        asset.setUpdateTime(LocalDateTime.now());
        assetMapper.updateById(asset);
        ImAppReleaseDownloadPo download = new ImAppReleaseDownloadPo();
        download.setAppId(release.getAppId());
        download.setReleaseId(release.getId());
        download.setAssetId(asset.getId());
        download.setClientVersion(currentVersion);
        download.setPlatform(asset.getPlatform());
        download.setArch(asset.getArch());
        download.setChannel(channel);
        download.setClientIp(clientIp);
        download.setUserAgent(userAgent);
        download.setCreateTime(LocalDateTime.now());
        downloadMapper.insert(download);
    }

    private static int compareVersion(String left, String right) {
        return ReleaseVersion.parse(left).compareTo(ReleaseVersion.parse(right));
    }
}
