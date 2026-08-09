package com.xy.lucky.system.function.release.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.media.dto.StoredObject;
import com.xy.lucky.system.function.media.service.OssStorageService;
import com.xy.lucky.system.function.release.domain.ImAppPo;
import com.xy.lucky.system.function.release.domain.ImAppReleaseAssetPo;
import com.xy.lucky.system.function.release.domain.ImAppReleasePo;
import com.xy.lucky.system.function.release.dto.AppReleaseRequest;
import com.xy.lucky.system.function.release.dto.AppReleaseVo;
import com.xy.lucky.system.function.release.mapper.ImAppMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseAssetMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseDownloadMapper;
import com.xy.lucky.system.function.release.mapper.ImAppReleaseMapper;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppReleaseServiceTest {
    private ImAppMapper appMapper;
    private ImAppReleaseMapper releaseMapper;
    private ImAppReleaseAssetMapper assetMapper;
    private OssStorageService ossStorageService;
    private AppReleaseService service;

    @BeforeEach
    void setUp() {
        appMapper = mock(ImAppMapper.class);
        releaseMapper = mock(ImAppReleaseMapper.class);
        assetMapper = mock(ImAppReleaseAssetMapper.class);
        ImAppReleaseDownloadMapper downloadMapper = mock(ImAppReleaseDownloadMapper.class);
        ossStorageService = mock(OssStorageService.class);
        service = new AppReleaseService(appMapper, releaseMapper, assetMapper, downloadMapper,
                ossStorageService, new ObjectMapper());
    }

    @Test
    void uploadAssetComputesSha256AndUsesGenericObjectUpload() throws Exception {
        byte[] bytes = "package-binary".getBytes();
        String checksum = sha256(bytes);
        MockMultipartFile file = new MockMultipartFile(
                "file", "Lucky_1.0.0_x64.dmg", "application/octet-stream", bytes);
        ImAppReleasePo release = new ImAppReleasePo();
        release.setId(20L);
        release.setAppId(10L);
        when(releaseMapper.selectById(20L)).thenReturn(release);
        when(ossStorageService.uploadFile(eq(file), eq("app-release/10/20/macos/aarch64"), eq(checksum)))
                .thenReturn(new StoredObject("im", "release/pkg.dmg", "https://cdn/release/pkg.dmg",
                        "application/octet-stream", bytes.length));
        when(assetMapper.insert(any(ImAppReleaseAssetPo.class))).thenReturn(1);

        ImAppReleaseAssetPo saved = service.uploadAsset(
                10L, 20L, "macOS", "aarch64", null, null, "tauri", null,
                null, null, checksum, "tauri-signature", "{\"minOs\":\"13\"}", file);

        assertThat(saved.getChecksumType()).isEqualTo("sha256");
        assertThat(saved.getChecksum()).isEqualTo(checksum);
        assertThat(saved.getPlatform()).isEqualTo("macos");
        assertThat(saved.getArch()).isEqualTo("aarch64");
        assertThat(saved.getTarget()).isEqualTo("macos-aarch64");
        assertThat(saved.getDistributionType()).isEqualTo("tauri");
        ArgumentCaptor<ImAppReleaseAssetPo> captor = ArgumentCaptor.forClass(ImAppReleaseAssetPo.class);
        verify(assetMapper).insert(captor.capture());
        assertThat(captor.getValue().getObjectKey()).isEqualTo("release/pkg.dmg");
    }

    @Test
    void uploadAssetRejectsChecksumMismatchAndMissingTauriSignature() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "Lucky_1.0.0_x64.dmg", "application/octet-stream", "package-binary".getBytes());
        ImAppReleasePo release = new ImAppReleasePo();
        release.setId(20L);
        release.setAppId(10L);
        when(releaseMapper.selectById(20L)).thenReturn(release);

        assertThatThrownBy(() -> service.uploadAsset(
                10L, 20L, "macos", "aarch64", null, null, "tauri", null,
                null, null, "bad", "tauri-signature", null, file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SHA-256");

        assertThatThrownBy(() -> service.uploadAsset(
                10L, 20L, "macos", "aarch64", null, null, "tauri", null,
                null, null, null, null, null, file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("签名");
    }

    @Test
    void saveReleaseValidatesVersionChannelAndGrayStrategy() {
        when(appMapper.selectById(10L)).thenReturn(new ImAppPo());
        ImAppReleasePo release = new ImAppReleasePo();
        release.setAppId(10L);
        release.setVersion("V1.2.3");
        release.setChannel("stable");
        release.setRolloutPercent(30);
        release.setGrayStrategy("{\"userIds\":[10001]}");
        when(releaseMapper.insert(any(ImAppReleasePo.class))).thenReturn(1);

        assertThat(service.saveRelease(release)).isTrue();
        assertThat(release.getVersion()).isEqualTo("1.2.3");
        assertThat(release.getTagName()).isEqualTo("v1.2.3");
        assertThat(release.getTargetCommitish()).isEqualTo("main");

        release.setId(null);
        release.setChannel("unknown");
        assertThatThrownBy(() -> service.saveRelease(release))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("发布渠道");
    }

    @Test
    void publishReleaseRequiresAtLeastOneEnabledAsset() {
        ImAppReleasePo release = new ImAppReleasePo();
        release.setId(20L);
        release.setAppId(10L);
        when(releaseMapper.selectById(20L)).thenReturn(release);
        when(assetMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.updateReleaseStatus(new AppReleaseRequest.ReleaseStatus(20L, (short) 1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("安装包资产");
    }

    @Test
    void checkUpdateReturnsMatchedAssetAndNeverOffersDowngrade() {
        ImAppPo app = new ImAppPo();
        app.setId(10L);
        when(appMapper.selectOne(any())).thenReturn(app);

        ImAppReleasePo release = publishedRelease("2.0.0", 20);
        release.setId(20L);
        release.setMinAppVersion("1.5.0");
        release.setAllowDowngrade(true);
        when(releaseMapper.selectList(any())).thenReturn(List.of(release));

        ImAppReleaseAssetPo asset = new ImAppReleaseAssetPo();
        asset.setId(30L);
        asset.setPlatform("android");
        asset.setArch("arm64-v8a");
        asset.setPackageType("apk");
        asset.setFileName("lucky-mobile.apk");
        asset.setDownloadUrl("https://cdn.example/lucky-mobile.apk");
        when(assetMapper.selectList(any())).thenReturn(List.of(asset));

        AppReleaseVo.ReleaseCheck update = service.checkUpdate(
                        "lucky-mobile", "stable", "1.0.0", 1,
                        "android", "arm64-v8a", "apk", null,
                        "install-1", "127.0.0.1", "test")
                .orElseThrow();
        assertThat(update.version()).isEqualTo("2.0.0");
        assertThat(update.fullPackageRequired()).isTrue();
        assertThat(update.asset().id()).isEqualTo(30L);

        release.setVersion("0.9.0");
        assertThat(service.checkUpdate(
                "lucky-mobile", "stable", "1.0.0", 1,
                "android", "arm64-v8a", "apk", null,
                "install-1", "127.0.0.1", "test")).isEmpty();
    }

    @Test
    void stableChannelSkipsPrereleaseEvenWhenPublished() {
        ImAppPo app = new ImAppPo();
        app.setId(10L);
        when(appMapper.selectOne(any())).thenReturn(app);
        ImAppReleasePo release = publishedRelease("2.0.0-rc.1", 1);
        release.setPrerelease(true);
        when(releaseMapper.selectList(any())).thenReturn(List.of(release));

        assertThat(service.checkUpdate(
                "lucky-desktop", "stable", "1.0.0", 0,
                "windows", "x86_64", null, null,
                "install-1", "127.0.0.1", "test")).isEmpty();
    }

    private ImAppReleasePo publishedRelease(String version, int buildNumber) {
        ImAppReleasePo release = new ImAppReleasePo();
        release.setVersion(version);
        release.setBuildNumber(buildNumber);
        release.setChannel("stable");
        release.setReleaseStatus((short) 1);
        release.setDraft(false);
        release.setPrerelease(false);
        release.setRolloutPercent(100);
        release.setPublishTime(LocalDateTime.now().minusMinutes(1));
        return release;
    }

    private String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
