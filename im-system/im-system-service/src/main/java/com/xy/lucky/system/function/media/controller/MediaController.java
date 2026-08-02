package com.xy.lucky.system.function.media.controller;

import com.xy.lucky.system.function.media.dto.MediaUploadVo;
import com.xy.lucky.system.function.media.service.MediaUploadService;
import com.xy.lucky.system.framework.auth.RequirePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 后台媒体上传端点。前端 uploadImageFile 默认打到 {@code /api/media/image/upload}，
 * 同时兼容带版本前缀的 {@code /api/{version}/media/image/upload}。
 * 走 AdminPermissionInterceptor（{@code /api/**} 需登录），无需额外权限点。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/media", "/api/{version}/media"})
@Tag(name = "ImMediaUpload", description = "后台媒体上传（S3 兼容对象存储）")
public class MediaController {

    private final MediaUploadService mediaUploadService;

    @PostMapping("/image/upload")
    @RequirePermission("im:oss")
    @Operation(summary = "上传图片，返回可访问 URL")
    public MediaUploadVo uploadImage(@RequestParam(value = "identifier", required = false) String identifier,
                                     @RequestParam(value = "prefix", required = false) String prefix,
                                     @RequestParam("file") MultipartFile file) {
        log.info("上传后台媒体图片: event=system.media action=upload status=received prefix={} fileSize={}", prefix, file == null ? 0 : file.getSize());
        return mediaUploadService.uploadImage(identifier, file, prefix);
    }
}
