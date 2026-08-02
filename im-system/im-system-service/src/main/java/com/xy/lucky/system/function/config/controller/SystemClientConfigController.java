package com.xy.lucky.system.function.config.controller;

import com.xy.lucky.system.function.config.dto.SystemConfigVo;
import com.xy.lucky.system.function.config.service.SystemConfigCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/client-config")
@Tag(name = "SystemClientConfig", description = "客户端运行配置")
public class SystemClientConfigController {

    private final SystemConfigCacheService configCacheService;

    @GetMapping
    @Operation(summary = "客户端拉取运行配置")
    public SystemConfigVo.ClientConfig config() {
        log.debug("客户端拉取运行配置: event=system.client-config action=query status=received");
        return configCacheService.clientConfig();
    }
}
