package com.xy.lucky.platform.service;

import com.xy.lucky.oss.client.OssProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.client.OssTemplate;
import com.xy.lucky.platform.domain.po.AssetPo;
import com.xy.lucky.platform.domain.po.ReleasePo;
import com.xy.lucky.platform.domain.vo.AssetVo;
import com.xy.lucky.platform.domain.vo.ReleaseVo;
import com.xy.lucky.platform.exception.ReleaseException;
import com.xy.lucky.platform.mapper.ReleaseAssetVoMapper;
import com.xy.lucky.platform.repository.UpdateAssetRepository;
import com.xy.lucky.platform.repository.UpdateReleaseRepository;
import com.xy.lucky.platform.utils.MD5Utils;
import com.xy.lucky.utils.id.IdUtils;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * 版本发布服务
 * 处理版本发布和资产管理
 * <p>
 * 处理逻辑：
 * 1. 创建版本信息
 * 2. 根据版本上传资产信息
 *
 */
@Slf4j
@Service
public class PlatformService {

    private final UpdateReleaseRepository releaseRepository;
    private final UpdateAssetRepository assetRepository;
    private final OssTemplate ossTemplate;
    private final OssProperties ossProperties;
    private final ReleaseAssetVoMapper releaseAssetVoMapper;

    @Autowired
    public PlatformService(UpdateReleaseRepository releaseRepository,
                           UpdateAssetRepository assetRepository,
                           OssTemplate ossTemplate,
                           OssProperties ossProperties,
                           ReleaseAssetVoMapper releaseAssetVoMapper) {
        this.releaseRepository = releaseRepository;
        this.assetRepository = assetRepository;
        this.ossTemplate = ossTemplate;
        this.ossProperties = ossProperties;
        this.releaseAssetVoMapper = releaseAssetVoMapper;
    }

    /**
     * 发布或更新版本信息
     *
     * @param createReleaseVo 版本创建信息
     * @return 版本信息
     */
    @Transactional
    public ReleaseVo publishRelease(ReleaseVo createReleaseVo) {
        log.info("开始处理版本发布请求，应用ID: {}，版本号: {}", createReleaseVo.getAppId(), createReleaseVo.getVersion());

        // 根据appId和版本号查找是否存在相同版本
        Optional<ReleasePo> existingRelease = releaseRepository.findByAppIdAndVersion(
                createReleaseVo.getAppId(), createReleaseVo.getVersion());

        ReleasePo release;
        if (existingRelease.isPresent()) {
            // 更新现有版本
            release = existingRelease.get();
            log.debug("发现现有版本，进行更新");

            if (StringUtils.hasText(createReleaseVo.getNotes())) {
                release.setNotes(createReleaseVo.getNotes());
            }

            if (StringUtils.hasText(createReleaseVo.getPubDate())) {
                release.setPubDate(createReleaseVo.getPubDate());
            }
        } else {
            // 创建新版本
            log.debug("未发现现有版本，创建新版本 appId: {} version: {}", createReleaseVo.getAppId(), createReleaseVo.getVersion());
            release = ReleasePo.builder()
                    .appId(createReleaseVo.getAppId())
                    .version(createReleaseVo.getVersion())
                    .notes(createReleaseVo.getNotes())
                    .pubDate(createReleaseVo.getPubDate())
                    .build();
        }

        ReleasePo savedRelease = releaseRepository.save(release);
        log.info("版本发布完成，版本ID: {}", savedRelease.getId());
        return releaseAssetVoMapper.toVo(savedRelease);
    }

    /**
     * 发布资产（上传文件并关联到版本）
     *
     * @param createAssetVo 资产创建信息
     * @param file          上传的文件
     * @return 资产信息
     */
    @Transactional
    public AssetVo publishAssets(AssetVo createAssetVo, FilePart file) {
        log.info("开始处理资产发布请求，版本号: {}，平台: {}", createAssetVo.getVersion(), createAssetVo.getPlatform());

        if (file == null || !StringUtils.hasText(file.filename())) {
            log.warn("上传的文件为空");
            throw new ReleaseException(ResultCode.RELEASE_FILE_EMPTY, "上传的文件为空");
        }

        java.nio.file.Path temp;
        try {
            temp = java.nio.file.Files.createTempFile("asset-", "-" + file.filename());
            file.transferTo(temp.toFile()).block();
        } catch (Exception e) {
            throw new ReleaseException(ResultCode.RELEASE_OPERATION_FAILED, "文件接收失败: " + e.getMessage());
        }

        MD5Utils.checkMD5(createAssetVo.getMd5(), temp);

        String filename = file.filename();

        // 查找关联的版本
        ReleasePo release = releaseRepository.findById(createAssetVo.getReleaseId())
                .orElseThrow(() -> {
                    log.warn("未找到指定的版本，版本ID: {}", createAssetVo.getReleaseId());
                    return new ReleaseException(ResultCode.RELEASE_NOT_FOUND, "指定的版本不存在");
                });

        log.debug("找到关联的版本，版本ID={}，版本号={}", release.getId(), release.getVersion());

        // 根据版本id和平台标识查找是否存在相同平台资产
        assetRepository.findByReleaseIdAndPlatform(createAssetVo.getReleaseId(), createAssetVo.getPlatform()).ifPresent(
                assetPo -> {
                    log.warn("已存在相同平台资产，请勿重复上传");
                    throw new ReleaseException(ResultCode.RELEASE_ASSET_DUPLICATE, "已存在相同平台资产，请勿重复上传");
                }
        );

        // 构造存储路径
        String bucket = ossProperties.getBucketName();
        String objectName = getObjectName(filename);

        String objectKey = String.format("releases/%s/%s/%s", release.getVersion(), createAssetVo.getPlatform(), objectName);

        String contentType = file.headers() != null && file.headers().getContentType() != null
                ? file.headers().getContentType().toString() : null;
        long size;
        try {
            size = java.nio.file.Files.size(temp);
        } catch (Exception e) {
            throw new ReleaseException(ResultCode.RELEASE_OPERATION_FAILED, "计算文件大小失败: " + e.getMessage());
        }

        log.info("开始上传文件到S3兼容存储，存储桶={}，对象键={}，大小={}字节", bucket, objectKey, size);

        try (java.io.InputStream in = java.nio.file.Files.newInputStream(temp)) {
            ossTemplate.putObject(bucket, objectKey, in, contentType);
            log.debug("文件上传成功");
        } catch (Exception e) {
            log.error("文件上传失败，存储桶={}，对象键={}", bucket, objectKey, e);
            throw new ReleaseException(ResultCode.RELEASE_OPERATION_FAILED, "文件上传失败: " + e.getMessage());
        }
        try {
            java.nio.file.Files.deleteIfExists(temp);
        } catch (Exception ignore) {
        }

        // 创建资产记录
        AssetPo assetPo = AssetPo.builder()
                .release(release)
                .fileName(filename)
                .platform(createAssetVo.getPlatform())
                .signature(createAssetVo.getSignature())
                .bucketName(bucket)
                .objectKey(objectKey)
                .contentType(contentType)
                .url(ossTemplate.getPresignedUrl(bucket, objectKey, 60 * 60 * 24))
                .fileSize(size)
                .build();

        AssetPo savedAsset = assetRepository.save(assetPo);
        log.info("资产发布完成，资产ID: {}", savedAsset.getId());

        return releaseAssetVoMapper.toVo(savedAsset);
    }

    private String getObjectName(String fileName) {
        String prefix = fileName.substring(fileName.lastIndexOf("."));
        return IdUtils.base62Uuid() + prefix;
    }
}
