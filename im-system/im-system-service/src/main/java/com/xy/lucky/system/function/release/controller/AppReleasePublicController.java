package com.xy.lucky.system.function.release.controller;

import com.xy.lucky.system.function.release.dto.AppReleaseVo;
import com.xy.lucky.system.function.release.service.AppReleaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 客户端只读 Release API。发布写操作仍只存在于需要 im:release 权限的后台接口。 */
@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{apiVersion}/releases")
@Tag(name = "AppReleasePublic", description = "桌面与移动客户端统一更新检查")
public class AppReleasePublicController {
    private final AppReleaseService appReleaseService;

    @GetMapping("/{appCode}/latest")
    @Operation(summary = "检查客户端更新", description = "无匹配更新、未命中灰度或无可用资产时返回 204")
    public ResponseEntity<AppReleaseVo.ReleaseCheck> latest(
            @PathVariable @NotBlank String appCode,
            @RequestParam @NotBlank String currentVersion,
            @RequestParam(defaultValue = "0") Integer currentBuildNumber,
            @RequestParam @NotBlank String platform,
            @RequestParam(required = false) String arch,
            @RequestParam(required = false) String packageType,
            @RequestParam(required = false) String variant,
            @RequestParam(required = false) String channel,
            @RequestHeader(value = "X-Release-Channel", required = false) String channelHeader,
            @RequestHeader(value = "X-Release-Device-Id", required = false) String deviceId,
            HttpServletRequest request
    ) {
        String resolvedChannel = firstNonBlank(channel, channelHeader, "stable");
        log.debug("检查客户端更新: event=system.release action=public-check appCode={} channel={} platform={} arch={}",
                appCode, resolvedChannel, platform, arch);
        return appReleaseService.checkUpdate(
                        appCode, resolvedChannel, currentVersion, currentBuildNumber,
                        platform, arch, packageType, variant, deviceId,
                        clientIp(request), request.getHeader("User-Agent"))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{appCode}/tauri/{target}/{arch}/{currentVersion}")
    @Operation(summary = "Tauri 动态更新检查", description = "响应严格遵循 Tauri v2 updater 协议")
    public ResponseEntity<AppReleaseVo.TauriUpdate> tauri(
            @PathVariable @NotBlank String appCode,
            @PathVariable @NotBlank String target,
            @PathVariable @NotBlank String arch,
            @PathVariable @NotBlank String currentVersion,
            @RequestParam(required = false) String channel,
            @RequestHeader(value = "X-Release-Channel", required = false) String channelHeader,
            @RequestHeader(value = "X-Release-Device-Id", required = false) String deviceId,
            HttpServletRequest request
    ) {
        String resolvedChannel = firstNonBlank(channel, channelHeader, "stable");
        return appReleaseService.tauriUpdate(
                        appCode, resolvedChannel, target, arch, currentVersion, deviceId,
                        clientIp(request), request.getHeader("User-Agent"))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) return value.trim();
        }
        return "stable";
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) return forwarded.split(",")[0].trim();
        String realIp = request.getHeader("X-Real-IP");
        return StringUtils.hasText(realIp) ? realIp.trim() : request.getRemoteAddr();
    }

    /** 客户端参数错误保持为 400，避免异常版本号或渠道被误报为服务端故障。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Void> invalidReleaseRequest(IllegalArgumentException exception) {
        log.debug("Release API 参数无效: {}", exception.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }
}
