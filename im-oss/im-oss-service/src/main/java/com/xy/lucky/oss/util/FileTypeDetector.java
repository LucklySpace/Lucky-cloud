package com.xy.lucky.oss.util;

import com.xy.lucky.oss.config.UploadWhitelistProperties;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.enums.StorageBucketEnum;
import com.xy.lucky.oss.exception.FileException;
import lombok.RequiredArgsConstructor;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于文件魔数的文件类型检测与白名单校验器。
 */
@Component
@RequiredArgsConstructor
public class FileTypeDetector {

    private static final String DEFAULT_MIME_TYPE = "application/octet-stream";
    /** 语音场景下等价于音频的规范 MIME。 */
    private static final String CANONICAL_AUDIO_MP4 = "audio/mp4";
    /**
     * MP4/ISO-BMFF 容器里承载音频（AAC）时的各种别名。
     * <p>
     * Android MediaRecorder 生成的 {@code .m4a} 文件其 ftyp brand 为 {@code isom}/{@code mp42}，
     * Tika 魔数探测会将其判成 {@code video/mp4}；iOS/部分编码器可能给出 {@code audio/x-m4a} 等。
     * 音频专用端点收到这些容器一律视为音频，统一归一化为 {@link #CANONICAL_AUDIO_MP4}。
     */
    private static final Set<String> AUDIO_MP4_CONTAINER_ALIASES = Set.of(
            "video/mp4", "application/mp4", "audio/x-m4a", "audio/m4a", "audio/mp4a-latm");

    private final Tika tika = new Tika();
    private final UploadWhitelistProperties uploadWhitelistProperties;

    /**
     * 检测上传文件类型并返回结构化结果。
     *
     * @param file 上传文件
     * @return 检测结果
     */
    public DetectedFileType detect(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FileException(ResultCode.PARAM_ERROR, "上传文件不能为空");
        }
        try (InputStream inputStream = new BufferedInputStream(file.getInputStream())) {
            String mimeType = normalizeMimeType(tika.detect(inputStream));
            StorageBucketEnum bucketEnum = StorageBucketEnum.fromMimeType(mimeType).orElse(StorageBucketEnum.OTHER);
            String extension = resolveExtensionByMimeType(mimeType);
            return new DetectedFileType(mimeType, extension, bucketEnum.getCode());
        } catch (IOException e) {
            throw new FileException(ResultCode.FILE_OPERATION_FAILED, "文件类型检测失败");
        }
    }

    /**
     * 基于对象头部字节的魔数检测（用于分片合并后无法拿到 MultipartFile 的场景）。
     *
     * @param headBytes 对象头部字节（足以覆盖魔数即可，无需完整文件）
     * @return 检测结果
     */
    public DetectedFileType detect(byte[] headBytes) {
        if (headBytes == null || headBytes.length == 0) {
            throw new FileException(ResultCode.PARAM_ERROR, "上传文件不能为空");
        }
        String mimeType = normalizeMimeType(tika.detect(headBytes));
        StorageBucketEnum bucketEnum = StorageBucketEnum.fromMimeType(mimeType).orElse(StorageBucketEnum.OTHER);
        String extension = resolveExtensionByMimeType(mimeType);
        return new DetectedFileType(mimeType, extension, bucketEnum.getCode());
    }

    /**
     * 检测文件类型并按场景归一化后再执行白名单校验，返回归一化后的检测结果。
     * <p>
     * 语音场景专用归一化：AAC 音频通常封装在 MP4/ISO-BMFF 容器里，Tika 魔数探测会把它判成
     * {@code video/mp4}（见 {@link #AUDIO_MP4_CONTAINER_ALIASES}）。音频专用端点收到这些容器一律
     * 视为音频，统一归一化为 {@code audio/mp4} 后再校验与落库，避免被误判为视频而拒绝上传。
     *
     * @param file  上传文件
     * @param scene 上传场景
     * @return 归一化并通过白名单校验后的检测结果（校验失败抛 {@link FileException}）
     */
    public DetectedFileType detectForScene(MultipartFile file, UploadScene scene) {
        DetectedFileType detected = normalizeForScene(detect(file), scene);
        validateByScene(detected, scene);
        return detected;
    }

    /**
     * 按场景对检测结果做等价归一化（当前仅音频场景的 MP4 容器归一化）。
     *
     * @param detected 原始检测结果
     * @param scene    上传场景
     * @return 归一化后的检测结果；非音频场景或无需归一化时原样返回
     */
    private DetectedFileType normalizeForScene(DetectedFileType detected, UploadScene scene) {
        if (scene != UploadScene.AUDIO) {
            return detected;
        }
        // MP4/ISO-BMFF 容器音频——既包括被 Tika 判成 video/mp4 的 AAC，也包括本就是 audio/mp4 的
        // iOS M4A——统一归一化为 audio/mp4，并用通用扩展名 m4a（Tika 对 audio/mp4 默认给 mp4a，
        // 播放器/系统对 .mp4a 识别度差）。落库 content-type=audio/mp4，两端播放器均可正常解码。
        if (CANONICAL_AUDIO_MP4.equals(detected.mimeType())
                || AUDIO_MP4_CONTAINER_ALIASES.contains(detected.mimeType())) {
            StorageBucketEnum bucketEnum = StorageBucketEnum.fromMimeType(CANONICAL_AUDIO_MP4)
                    .orElse(StorageBucketEnum.AUDIO);
            return new DetectedFileType(CANONICAL_AUDIO_MP4, "m4a", bucketEnum.getCode());
        }
        return detected;
    }

    /**
     * 解析客户端声明的 MIME 类型（用于分片初始化阶段的快速失败校验）。
     * <p>
     * 优先使用客户端提供的 contentType；缺失时按文件名后缀推断。注意：这只是初始化阶段的
     * 声明式门槛，真正的可信校验发生在合并后对象头部字节的魔数探测。
     *
     * @param contentType 客户端声明的 Content-Type
     * @param fileName    客户端提供的文件名
     * @return 归一化后的声明 MIME 类型
     */
    public String resolveDeclaredMimeType(String contentType, String fileName) {
        String normalized = normalizeMimeType(contentType);
        if (!DEFAULT_MIME_TYPE.equals(normalized)) {
            return normalized;
        }
        if (fileName != null && !fileName.isBlank()) {
            return normalizeMimeType(tika.detect(fileName));
        }
        return DEFAULT_MIME_TYPE;
    }

    /**
     * 按场景执行上传白名单校验。
     *
     * @param detectedFileType 已检测的文件类型
     * @param scene            上传场景
     */
    public void validateByScene(DetectedFileType detectedFileType, UploadScene scene) {
        validateWhitelist(detectedFileType.mimeType(), resolveWhitelist(scene), scene.getLabel());
    }

    /**
     * 按场景对给定 MIME 执行上传白名单校验。
     *
     * @param mimeType MIME 类型
     * @param scene    上传场景
     */
    public void validateByScene(String mimeType, UploadScene scene) {
        validateWhitelist(mimeType, resolveWhitelist(scene), scene.getLabel());
    }

    /**
     * 解析场景对应的白名单集合。
     *
     * @param scene 上传场景
     * @return 白名单（MIME 集合）
     */
    private Set<String> resolveWhitelist(UploadScene scene) {
        return switch (scene) {
            case FILE -> uploadWhitelistProperties.getFile();
            case IMAGE -> uploadWhitelistProperties.getImage();
            case AVATAR -> uploadWhitelistProperties.getAvatar();
            case AUDIO -> uploadWhitelistProperties.getAudio();
        };
    }

    /**
     * 白名单校验。
     *
     * @param mimeType  MIME 类型
     * @param whitelist 白名单
     * @param sceneName 场景名称
     */
    public void validateWhitelist(String mimeType, Set<String> whitelist, String sceneName) {
        Set<String> normalizedWhitelist = whitelist == null
                ? Set.of()
                : whitelist.stream()
                .map(this::normalizeMimeType)
                .collect(Collectors.toSet());
        if (normalizedWhitelist.isEmpty()) {
            throw new FileException(sceneName + "上传白名单未配置");
        }
        if (!normalizedWhitelist.contains(normalizeMimeType(mimeType))) {
            throw new FileException(sceneName + "不支持该文件类型: " + mimeType);
        }
    }

    /**
     * 归一化 MIME 类型字符串。
     *
     * @param mimeType 原始 MIME
     * @return 归一化后的 MIME
     */
    public String normalizeMimeType(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return DEFAULT_MIME_TYPE;
        }
        String lower = mimeType.trim().toLowerCase(Locale.ROOT);
        int semicolonIndex = lower.indexOf(';');
        if (semicolonIndex > 0) {
            lower = lower.substring(0, semicolonIndex).trim();
        }
        return lower.isBlank() ? DEFAULT_MIME_TYPE : lower;
    }

    /**
     * 根据 MIME 解析默认扩展名。
     *
     * @param mimeType MIME 类型
     * @return 扩展名（不含 "."）
     */
    public String resolveExtensionByMimeType(String mimeType) {
        try {
            String extension = MimeTypes.getDefaultMimeTypes()
                    .forName(normalizeMimeType(mimeType))
                    .getExtension();
            if (extension == null || extension.isBlank()) {
                return "bin";
            }
            return extension.startsWith(".") ? extension.substring(1) : extension;
        } catch (MimeTypeException e) {
            return "bin";
        }
    }

    /**
     * 文件类型检测结果。
     *
     * @param mimeType   识别出的 MIME 类型
     * @param extension  推荐扩展名（不含 "."）
     * @param bucketCode 推荐桶编码
     */
    public record DetectedFileType(String mimeType, String extension, String bucketCode) {
    }

    /**
     * 上传场景定义。
     */
    public enum UploadScene {
        FILE("文件"),
        IMAGE("图片"),
        AVATAR("头像"),
        AUDIO("音频");

        private final String label;

        UploadScene(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
