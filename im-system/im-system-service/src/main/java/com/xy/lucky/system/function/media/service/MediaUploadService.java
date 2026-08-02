package com.xy.lucky.system.function.media.service;

import com.xy.lucky.system.function.media.dto.MediaUploadVo;
import com.xy.lucky.system.function.media.dto.StoredObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 通用后台图片上传（对应 {@code /api/media/image/upload}）。
 * 复用 {@link OssStorageService} 写入 S3 兼容对象存储。
 * <p>
 * 对象键前缀由调用方给定（如表情走 {@code sticker/{packId}/items}），
 * 缺省时落到 {@code im-system/{yyyy/MM/dd}/}。前缀为客户端传入，做白名单校验防脏键。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaUploadService {

    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /** 仅允许字母数字与 / _ - ，避免脏对象键。 */
    private static final java.util.regex.Pattern SAFE_PREFIX = java.util.regex.Pattern.compile("[A-Za-z0-9_\\-/]{1,100}");

    private final OssStorageService ossStorageService;

    public MediaUploadVo uploadImage(String identifier, MultipartFile file, String prefix) {
        // identifier 为内容哈希，作对象名实现同内容幂等去重（缺省时服务内回退随机名）
        String resolvedPrefix = resolvePrefix(prefix);
        StoredObject object = ossStorageService.upload(file, resolvedPrefix, identifier);
        log.info("后台图片上传完成: event=system.media action=upload-image status=success identifier={} prefix={} bucket={} objectKey={} contentType={} size={}",
                identifier, resolvedPrefix, object.bucket(), object.objectKey(), object.contentType(), object.size());
        return new MediaUploadVo(object.url(), object.url(), object.bucket(), object.objectKey());
    }

    private String resolvePrefix(String prefix) {
        if (StringUtils.hasText(prefix) && !prefix.contains("..") && SAFE_PREFIX.matcher(prefix).matches()) {
            return prefix;
        }
        return "im-system/" + LocalDate.now().format(DATE_PATH);
    }
}
